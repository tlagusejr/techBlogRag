package techblograg.demo.domain.article;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends JpaRepository<ArticleEntity, Long> {

    Optional<ArticleEntity> findBySourceIdAndExternalId(String sourceId, String externalId);

    List<ArticleEntity> findBy(Sort sort, Limit limit);

    /**
     * 목록 API 전용. content 컬럼을 아예 SELECT 하지 않는다.
     * publishedAt이 null인 글(피드에 날짜가 없는 경우)은 뒤로 보내고,
     * 동일 시각 글이 페이지 경계에서 섞이지 않도록 id로 타이브레이크한다.
     */
    /**
     * 색인이 필요한 글만. 주기 실행에서 매번 전체 글을 로드하지 않기 위한 쿼리다.
     * contentHash가 null이면 색인해도 indexedHash가 null로 남아 매 주기 재임베딩되므로 제외한다.
     */
    @Query("""
            select a from ArticleEntity a
            where a.content is not null
              and a.contentHash is not null
              and (a.indexedHash is null or a.indexedHash <> a.contentHash)
            """)
    List<ArticleEntity> findNeedingIndex();

    @Query(value = """
            select new techblograg.demo.domain.article.ArticleSummary(
                a.id, a.sourceId, a.url, a.title, a.author, a.publishedAt)
            from ArticleEntity a
            order by a.publishedAt desc nulls last, a.id desc
            """,
            countQuery = "select count(a) from ArticleEntity a")
    Page<ArticleSummary> findSummaries(Pageable pageable);
}