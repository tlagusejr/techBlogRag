package techblograg.demo.ingest.rss;

import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.springframework.stereotype.Component;
import techblograg.demo.domain.article.IncomingArticle;
import techblograg.demo.domain.source.FeedSource;

import java.net.URI;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Component
public class RomeRssFeedReader implements RssFeedReader {

    @Override
    public List<IncomingArticle> read(FeedSource source) {
        try (XmlReader xmlReader = new XmlReader(URI.create(source.url()).toURL())) {
            SyndFeed feed = new SyndFeedInput().build(xmlReader);
            return feed.getEntries().stream()
                    .map(entry -> toIncoming(entry, source))
                    .toList();
        } catch (Exception e) {
            throw new RuntimeException("Failed to read feed: " + source.url(), e);
        }
    }

    private IncomingArticle toIncoming(SyndEntry entry, FeedSource source) {
        String externalId = Optional.ofNullable(entry.getUri())
                .filter(s -> !s.isBlank())
                .orElse(entry.getLink());
        java.time.Instant published = toInstant(entry.getPublishedDate());
        java.time.Instant updated = toInstant(entry.getUpdatedDate());
        // Atom feed (예: Naver D2) 처럼 <published>가 없고 <updated>만 있는 경우
        // 정렬용 publishedAt을 잃지 않도록 폴백
        return new IncomingArticle(
                source.id(),
                externalId,
                entry.getLink(),
                entry.getTitle(),
                entry.getAuthor(),
                null,
                published != null ? published : updated,
                updated
        );
    }

    private java.time.Instant toInstant(Date date) {
        return date != null ? date.toInstant() : null;
    }
}
