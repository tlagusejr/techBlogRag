package techblograg.demo.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import techblograg.demo.config.RssProperties;
import techblograg.demo.domain.article.ArticleEntity;
import techblograg.demo.domain.article.ArticleRepository;
import techblograg.demo.domain.article.IncomingArticle;
import techblograg.demo.domain.source.FeedSource;
import techblograg.demo.ingest.rss.RssFeedReader;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleIngestService {

    private final RssProperties rssProperties;
    private final RssFeedReader rssFeedReader;
    private final ArticleRepository articleRepository;

    public void ingestAll() {
        int inserted = 0, updated = 0, unchanged = 0;
        for (FeedSource source : rssProperties.sources()) {
            try {
                IngestCounts c = ingestOne(source);
                inserted += c.inserted;
                updated += c.updated;
                unchanged += c.unchanged;
            } catch (Exception e) {
                log.warn("Ingest failed for {} ({})", source.name(), source.url(), e);
            }
        }
        log.info("Ingest complete: inserted={}, updated={}, unchanged={}", inserted, updated, unchanged);
    }

    private IngestCounts ingestOne(FeedSource source) {
        List<IncomingArticle> incoming = rssFeedReader.read(source);
        Instant now = Instant.now();
        int ins = 0, upd = 0, unc = 0;

        for (IncomingArticle in : incoming) {
            String hash = contentHash(in.title(), in.content());
            Optional<ArticleEntity> existingOpt =
                    articleRepository.findBySourceIdAndExternalId(source.id(), in.externalId());

            if (existingOpt.isEmpty()) {
                Instant lastModified = in.updatedAt() != null
                        ? in.updatedAt()
                        : (in.publishedAt() != null ? in.publishedAt() : now);
                articleRepository.save(ArticleEntity.builder()
                        .sourceId(source.id())
                        .externalId(in.externalId())
                        .url(in.url())
                        .title(in.title())
                        .author(in.author())
                        .content(in.content())
                        .contentHash(hash)
                        .publishedAt(in.publishedAt())
                        .firstSeenAt(now)
                        .lastModifiedAt(lastModified)
                        .fetchedAt(now)
                        .build());
                ins++;
            } else {
                ArticleEntity existing = existingOpt.get();
                boolean atomUpdated = in.updatedAt() != null
                        && in.updatedAt().isAfter(existing.getLastModifiedAt());
                boolean hashChanged = !hash.equals(existing.getContentHash());

                if (atomUpdated || hashChanged) {
                    existing.setTitle(in.title());
                    existing.setAuthor(in.author());
                    existing.setContent(in.content());
                    existing.setContentHash(hash);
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
        return new IngestCounts(ins, upd, unc);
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

    private record IngestCounts(int inserted, int updated, int unchanged) {
    }
}
