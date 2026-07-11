package techblograg.demo.ingest.scraper;

public interface ArticleScraper {
    String extractContent(String url, String sourceId);
}
