package techblograg.demo.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import techblograg.demo.config.RssProperties;
import techblograg.demo.domain.source.FeedSource;
import techblograg.demo.domain.source.FeedSourceEntity;
import techblograg.demo.domain.source.FeedSourceRepository;

import java.time.Instant;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class FeedSourceSeeder {

    @Bean
    ApplicationRunner seedFeedSources(RssProperties rssProperties,
                                      FeedSourceRepository repository) {
        return args -> {
            Instant now = Instant.now();
            int inserted = 0;
            for (FeedSource src : rssProperties.sources()) {
                if (repository.existsById(src.id())) continue;
                repository.save(FeedSourceEntity.builder()
                        .id(src.id())
                        .name(src.name())
                        .url(src.url())
                        .enabled(true)
                        .createdAt(now)
                        .updatedAt(now)
                        .build());
                inserted++;
            }
            if (inserted > 0) log.info("Seeded {} feed source(s) from application.yaml", inserted);
        };
    }
}
