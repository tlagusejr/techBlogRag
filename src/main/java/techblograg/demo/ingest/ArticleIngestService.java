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
            int inserted = 0, updated = 0, unchanged = 0, scraped = 0;
            List<FeedSourceEntity> sources = feedSourceRepository.findAllByEnabledTrue();
            for (FeedSourceEntity entity : sources) {
                FeedSource source = entity.toDomain();
                try {
                    IngestCounts c = ingestOne(source);
                    inserted += c.inserted;
                    updated += c.updated;
                    unchanged += c.unchanged;
                    scraped += c.scraped;
                } catch (Exception e) {
                    log.warn("Ingest failed for {} ({})", source.name(), source.url(), e);
                }
            }
            log.info("Ingest complete: inserted={}, updated={}, unchanged={}, scraped={}",
                    inserted, updated, unchanged, scraped);
            return true;
        } finally {
            running.set(false);
        }
    }

    private IngestCounts ingestOne(FeedSource source) {
        List<IncomingArticle> incoming = rssFeedReader.read(source);
        Instant now = Instant.now();
        int ins = 0, upd = 0, unc = 0, scr = 0;

        for (IncomingArticle in : incoming) {
            Optional<ArticleEntity> existingOpt =
                    articleRepository.findBySourceIdAndExternalId(source.id(), in.externalId());

            if (existingOpt.isEmpty()) {
                String content = scrapeWithDelay(in.url(), source.id());
                if (content != null) scr++;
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
                        .build());
                ins++;
            } else {
                ArticleEntity existing = existingOpt.get();

                // Backfill content if missing (one-time migration effect on first run after scraper added)
                if (existing.getContent() == null) {
                    String scraped = scrapeWithDelay(existing.getUrl(), source.id());
                    if (scraped != null) {
                        existing.setContent(scraped);
                        scr++;
                    }
                }

                String newHash = contentHash(in.title(), existing.getContent());
                boolean atomUpdated = in.updatedAt() != null
                        && in.updatedAt().isAfter(existing.getLastModifiedAt());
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
        return new IngestCounts(ins, upd, unc, scr);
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

    private record IngestCounts(int inserted, int updated, int unchanged, int scraped) {
    }
}
