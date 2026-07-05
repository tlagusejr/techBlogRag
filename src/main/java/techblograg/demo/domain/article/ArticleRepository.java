package techblograg.demo.domain.article;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends JpaRepository<ArticleEntity, Long> {

    Optional<ArticleEntity> findBySourceIdAndExternalId(String sourceId, String externalId);

    List<ArticleEntity> findAll(Sort sort);

    List<ArticleEntity> findBy(Sort sort, Limit limit);
}
