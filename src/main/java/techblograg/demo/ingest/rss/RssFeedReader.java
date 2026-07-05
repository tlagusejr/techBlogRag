package techblograg.demo.ingest.rss;

import techblograg.demo.domain.article.Article;
import techblograg.demo.domain.source.FeedSource;

import java.util.List;

public interface RssFeedReader {
    List<Article> read(FeedSource source);
}