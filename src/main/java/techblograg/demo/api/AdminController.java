package techblograg.demo.api;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.domain.source.FeedSourceRepository;
import techblograg.demo.ingest.ArticleIngestService;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ArticleIngestService ingestService;
    private final FeedSourceRepository feedSourceRepository;

    @PostMapping("/ingest")
    public Map<String, Object> triggerIngest() {
        if (ingestService.isRunning()) {
            return Map.of("status", "already_running");
        }
        Thread t = new Thread(ingestService::ingestAll, "admin-ingest");
        t.setDaemon(true);
        t.start();
        return Map.of("status", "started");
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of("running", ingestService.isRunning());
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
