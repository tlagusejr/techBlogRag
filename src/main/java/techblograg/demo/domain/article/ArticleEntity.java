package techblograg.demo.domain.article;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(
        name = "article",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_article_source_external",
                columnNames = {"source_id", "external_id"}),
        indexes = @Index(name = "idx_article_published_at", columnList = "published_at DESC")
)
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArticleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_id", nullable = false, length = 50)
    private String sourceId;

    @Column(name = "external_id", nullable = false, columnDefinition = "TEXT")
    private String externalId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String url;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String title;

    @Column(length = 500)
    private String author;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_modified_at", nullable = false)
    private Instant lastModifiedAt;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    /**
     * 본문 스크랩 연속 실패 횟수. 성공하면 0으로 리셋된다.
     * 이 값으로 재시도 간격을 늘려, 구조적으로 긁을 수 없는 글(JS 렌더링 등)을
     * 매 인제스트 사이클마다 다시 요청하지 않도록 막는다.
     * 기존 행에도 컬럼이 추가되도록 default 0 을 DDL에 직접 명시한다.
     */
    @Column(name = "scrape_attempts", nullable = false,
            columnDefinition = "integer default 0 not null")
    private int scrapeAttempts;

    @Column(name = "last_scrape_attempt_at")
    private Instant lastScrapeAttemptAt;

    /**
     * 마지막으로 색인한 시점의 contentHash.
     * contentHash와 같으면 본문이 그대로라는 뜻이므로 재임베딩을 건너뛴다.
     */
    @Column(name = "indexed_hash", length = 64)
    private String indexedHash;

    public Article toApi() {
        return new Article(
                sourceId, url, title, author, content,
                publishedAt, lastModifiedAt, fetchedAt);
    }
}
