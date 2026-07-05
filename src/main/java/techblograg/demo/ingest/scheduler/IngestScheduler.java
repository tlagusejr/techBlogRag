package techblograg.demo.ingest.scheduler;

import org.springframework.stereotype.Component;

@Component
public class IngestScheduler {

    // @Scheduled(cron = "0 */30 * * * *")
    public void ingest() {
        // TODO: iterate FeedSource, delegate to RssFeedReader + ArticleScraper
    }
}