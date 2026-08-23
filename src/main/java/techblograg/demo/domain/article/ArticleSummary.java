package techblograg.demo.domain.article;

import java.time.Instant;

/**
 * 목록 조회용 경량 DTO. 본문(content)은 최대 50,000자까지 커질 수 있어
 * 목록 응답에는 절대 포함하지 않는다.
 */
public record ArticleSummary(
        Long id,
        String sourceId,
        String url,
        String title,
        String author,
        Instant publishedAt
) {
}