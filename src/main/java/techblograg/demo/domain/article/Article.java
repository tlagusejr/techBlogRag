package techblograg.demo.domain.article;

import java.time.Instant;

public record Article(
        String sourceId,
        String url,
        String title,
        String author,
        String content,
        Instant publishedAt,
        Instant lastModifiedAt,
        Instant fetchedAt
) {
}
