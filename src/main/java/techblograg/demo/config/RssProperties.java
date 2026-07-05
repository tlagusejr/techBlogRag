package techblograg.demo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import techblograg.demo.domain.source.FeedSource;

import java.util.List;

@ConfigurationProperties(prefix = "app.rss")
public record RssProperties(List<FeedSource> sources) {
}