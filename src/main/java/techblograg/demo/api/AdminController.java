package techblograg.demo.api;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.domain.source.FeedSourceRepository;
import techblograg.demo.eval.EvalResult;
import techblograg.demo.eval.RetrievalEvaluator;
import techblograg.demo.ingest.ArticleIndexer;
import techblograg.demo.ingest.ArticleIngestService;
import techblograg.demo.ingest.IngestPipeline;
import techblograg.demo.vectorstore.ChunkStore;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ArticleIngestService ingestService;
    private final FeedSourceRepository feedSourceRepository;
    private final ArticleIndexer articleIndexer;
    private final IngestPipeline pipeline;
    private final ChunkStore chunkStore;
    private final RetrievalEvaluator evaluator;

    /** 수집 후 색인까지 이어서 실행한다 — 수집만 하면 새 글이 검색되지 않는다. */
    @PostMapping("/ingest")
    public Map<String, Object> triggerIngest() {
        if (pipeline.isRunning()) {
            return Map.of("status", "already_running");
        }
        Thread t = new Thread(pipeline::run, "admin-ingest");
        t.setDaemon(true);
        t.start();
        return Map.of("status", "started");
    }

    @PostMapping("/reindex")
    public Map<String, Object> triggerReindex() {
        if (articleIndexer.isRunning()) {
            return Map.of("status", "already_running");
        }
        Thread t = new Thread(articleIndexer::indexAll, "admin-reindex");
        t.setDaemon(true);
        t.start();
        return Map.of("status", "started");
    }

    /**
     * 골든셋으로 검색 품질을 측정한다.
     * 청크 크기나 임계값을 바꾼 뒤 이 수치가 좋아졌는지 확인하고 판단할 것.
     */
    @GetMapping("/eval")
    public EvalResult eval(@RequestParam(defaultValue = "10") @Min(1) int topK) {
        return evaluator.run(topK);
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        boolean ingesting = ingestService.isRunning();
        boolean indexing = articleIndexer.isRunning();
        return Map.of(
                "running", ingesting || indexing,   // 기존 admin.html 호환
                "ingesting", ingesting,
                "indexing", indexing,
                "chunks", chunkStore.count());
    }

    @GetMapping("/sources")
    public List<Map<String, Object>> sources() {
        return feedSourceRepository.findAll().stream()
                .map(e -> Map.<String, Object>of(
                        "id", e.getId(),
                        "name", e.getName(),
                        "url", e.getUrl(),
                        "enabled", e.isEnabled()))
                .toList();
    }
}
