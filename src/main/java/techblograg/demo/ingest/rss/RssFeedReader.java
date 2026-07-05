package techblograg.demo.ingest.rss;

import techblograg.demo.domain.article.IncomingArticle;
import techblograg.demo.domain.source.FeedSource;

import java.util.List;

public interface RssFeedReader {
    List<IncomingArticle> read(FeedSource source);
}
