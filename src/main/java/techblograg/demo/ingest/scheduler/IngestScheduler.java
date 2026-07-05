package techblograg.demo.ingest.scheduler;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import techblograg.demo.ingest.ArticleIngestService;

@Component
@RequiredArgsConstructor
public class IngestScheduler {

    private final ArticleIngestService ingestService;

    @PostConstruct
    public void onStartup() {
        ingestService.ingestAll();
    }

    @Scheduled(cron = "${app.ingest.cron}")
    public void scheduled() {
        ingestService.ingestAll();
    }
}
