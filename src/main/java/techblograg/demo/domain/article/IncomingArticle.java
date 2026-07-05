package techblograg.demo.domain.article;

import java.time.Instant;

public record IncomingArticle(
        String sourceId,
        String externalId,
        String url,
        String title,
        String author,
        String content,
        Instant publishedAt,
        Instant updatedAt
) {
}
