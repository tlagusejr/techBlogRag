package techblograg.demo.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 수집 → 색인을 한 번에 실행한다.
 * <p>
 * 색인을 인제스트 루프 <em>안</em>이 아니라 뒤에 이어 붙인 이유:
 * 스크래핑과 임베딩을 한 루프에서 돌리면 어느 쪽이 느린지 로그로 구분할 수 없고,
 * 인제스트 중 발생한 예외가 색인까지 막는다. 두 단계는 각자 동시 실행 가드를 가진다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestPipeline {

    private final ArticleIngestService ingestService;
    private final ArticleIndexer articleIndexer;

    public void run() {
        try {
            ingestService.ingestAll();
        } catch (Exception e) {
            // 수집이 실패해도 이전에 수집됐지만 아직 색인되지 않은 글은 처리해야 한다.
            log.warn("Ingest failed; proceeding to indexing anyway", e);
        }
        articleIndexer.indexAll();
    }

    public boolean isRunning() {
        return ingestService.isRunning() || articleIndexer.isRunning();
    }
}
