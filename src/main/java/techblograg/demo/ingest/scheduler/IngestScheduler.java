package techblograg.demo.ingest.scheduler;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import techblograg.demo.ingest.ArticleIngestService;

@Component
@RequiredArgsConstructor
public class IngestScheduler {

    private final ArticleIngestService ingestService;

    // @PostConstruct로 동기 실행하면 스크래핑이 끝날 때까지 앱 부팅이 멈춘다.
    // 준비 완료 후 별도 스레드에서 돌린다.
    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        ingestService.ingestAll();
    }

    @Scheduled(cron = "${app.ingest.cron}")
    public void scheduled() {
        ingestService.ingestAll();
    }
}
