package techblograg.demo.domain.article;

import java.time.Instant;

public record Article(
        String id,
        String sourceId,
        String url,
        String title,
        String author,
        String content,
        Instant publishedAt,
        Instant fetchedAt
) {
}