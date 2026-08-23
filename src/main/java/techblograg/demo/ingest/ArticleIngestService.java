package techblograg.demo.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import techblograg.demo.domain.article.ArticleEntity;
import techblograg.demo.domain.article.ArticleRepository;
import techblograg.demo.domain.article.IncomingArticle;
import techblograg.demo.domain.source.FeedSource;
import techblograg.demo.domain.source.FeedSourceEntity;
import techblograg.demo.domain.source.FeedSourceRepository;
import techblograg.demo.ingest.rss.RssFeedReader;
import techblograg.demo.ingest.scraper.ArticleScraper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleIngestService {

    private static final long SCRAPE_DELAY_MS = 500;

    /** 이 횟수만큼 연속 실패하면 해당 글의 본문 수집을 영구 포기한다. */
    private static final int MAX_SCRAPE_ATTEMPTS = 6;
    /** 재시도 간격: 1h → 2h → 4h → 8h → 16h (24h 상한). */
    private static final long BACKOFF_BASE_HOURS = 1;
    private static final long BACKOFF_MAX_HOURS = 24;

    private final FeedSourceRepository feedSourceRepository;
    private final RssFeedReader rssFeedReader;
    private final ArticleScraper articleScraper;
    private final ArticleRepository articleRepository;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public boolean isRunning() {
        return running.get();
    }

    public boolean ingestAll() {
        if (!running.compareAndSet(false, true)) {
            log.info("Ingest already in progress — skipping trigger");
            return false;
        }
        try {
            int inserted = 0, updated = 0, unchanged = 0;
            int scraped = 0, scrapeFailed = 0, scrapeDeferred = 0;
            List<FeedSourceEntity> sources = feedSourceRepository.findAllByEnabledTrue();
            for (FeedSourceEntity entity : sources) {
                FeedSource source = entity.toDomain();
                try {
                    IngestCounts c = ingestOne(source);
                    inserted += c.inserted;
                    updated += c.updated;
                    unchanged += c.unchanged;
                    scraped += c.scraped;
                    scrapeFailed += c.scrapeFailed;
                    scrapeDeferred += c.scrapeDeferred;
                } catch (Exception e) {
                    log.warn("Ingest failed for {} ({})", source.name(), source.url(), e);
                }
            }
            log.info("Ingest complete: inserted={}, updated={}, unchanged={}, "
                            + "scraped={}, scrapeFailed={}, scrapeDeferred={}",
                    inserted, updated, unchanged, scraped, scrapeFailed, scrapeDeferred);
            return true;
        } finally {
            running.set(false);
        }
    }

    private IngestCounts ingestOne(FeedSource source) {
        List<IncomingArticle> incoming = rssFeedReader.read(source);
        Instant now = Instant.now();
        int ins = 0, upd = 0, unc = 0, scr = 0, fail = 0, def = 0;

        for (IncomingArticle in : incoming) {
            Optional<ArticleEntity> existingOpt =
                    articleRepository.findBySourceIdAndExternalId(source.id(), in.externalId());

            if (existingOpt.isEmpty()) {
                String content = scrapeWithDelay(in.url(), source.id());
                if (content != null) scr++; else fail++;
                String hash = contentHash(in.title(), content);
                Instant lastModified = in.updatedAt() != null
                        ? in.updatedAt()
                        : (in.publishedAt() != null ? in.publishedAt() : now);
                articleRepository.save(ArticleEntity.builder()
                        .sourceId(source.id())
                        .externalId(in.externalId())
                        .url(in.url())
                        .title(in.title())
                        .author(in.author())
                        .content(content)
                        .contentHash(hash)
                        .publishedAt(in.publishedAt())
                        .firstSeenAt(now)
                        .lastModifiedAt(lastModified)
                        .fetchedAt(now)
                        .scrapeAttempts(content != null ? 0 : 1)
                        .lastScrapeAttemptAt(now)
                        .build());
                ins++;
            } else {
                ArticleEntity existing = existingOpt.get();

                boolean atomUpdated = in.updatedAt() != null
                        && in.updatedAt().isAfter(existing.getLastModifiedAt());

                if (shouldScrape(existing, atomUpdated, now)) {
                    String rescraped = scrapeWithDelay(existing.getUrl(), source.id());
                    existing.setLastScrapeAttemptAt(now);
                    if (rescraped != null) {
                        existing.setContent(rescraped);
                        existing.setScrapeAttempts(0);
                        scr++;
                    } else {
                        existing.setScrapeAttempts(existing.getScrapeAttempts() + 1);
                        fail++;
                    }
                } else if (existing.getContent() == null) {
                    def++;
                }

                String newHash = contentHash(in.title(), existing.getContent());
                boolean hashChanged = !newHash.equals(existing.getContentHash());

                if (atomUpdated || hashChanged) {
                    existing.setTitle(in.title());
                    existing.setAuthor(in.author());
                    existing.setContentHash(newHash);
                    existing.setLastModifiedAt(
                            in.updatedAt() != null ? in.updatedAt() : now);
                    existing.setFetchedAt(now);
                    upd++;
                } else {
                    existing.setFetchedAt(now);
                    unc++;
                }
                articleRepository.save(existing);
            }
        }
        return new IngestCounts(ins, upd, unc, scr, fail, def);
    }

    /**
     * 본문 재수집 여부. 매 사이클마다 전부 다시 긁으면 소스 사이트에 부담이므로
     * 명확한 신호가 있거나, 백오프 대기 시간이 지난 경우에만 요청한다.
     */
    private boolean shouldScrape(ArticleEntity existing, boolean atomUpdated, Instant now) {
        // 피드가 원문 수정을 알린 경우는 확실한 신호이므로 백오프와 무관하게 재수집한다.
        if (atomUpdated) return true;
        // 이미 본문이 있으면 건드리지 않는다.
        if (existing.getContent() != null) return false;
        return retryDue(existing, now);
    }

    private boolean retryDue(ArticleEntity existing, Instant now) {
        int attempts = existing.getScrapeAttempts();
        // 스크래퍼 도입 이전에 저장된 데이터 백필 (시도 이력이 없음)
        if (attempts == 0) return true;
        // JS 렌더링 페이지처럼 구조적으로 못 긁는 글을 30분마다 영원히 두드리지 않도록 포기한다.
        if (attempts >= MAX_SCRAPE_ATTEMPTS) return false;
        Instant last = existing.getLastScrapeAttemptAt();
        if (last == null) return true;
        return !now.isBefore(last.plus(backoff(attempts)));
    }

    private Duration backoff(int attempts) {
        long hours = Math.min(BACKOFF_BASE_HOURS << (attempts - 1), BACKOFF_MAX_HOURS);
        return Duration.ofHours(hours);
    }

    private String scrapeWithDelay(String url, String sourceId) {
        String content = articleScraper.extractContent(url, sourceId);
        try {
            Thread.sleep(SCRAPE_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return content;
    }

    private String contentHash(String title, String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String joined = (title != null ? title : "") + "|" + (content != null ? content : "");
            byte[] digest = md.digest(joined.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record IngestCounts(int inserted, int updated, int unchanged,
                                int scraped, int scrapeFailed, int scrapeDeferred) {
    }
}
