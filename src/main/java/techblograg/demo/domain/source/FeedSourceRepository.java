package techblograg.demo.domain.source;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeedSourceRepository extends JpaRepository<FeedSourceEntity, String> {
    List<FeedSourceEntity> findAllByEnabledTrue();
}
