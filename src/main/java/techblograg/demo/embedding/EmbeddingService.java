package techblograg.demo.embedding;

import techblograg.demo.domain.article.Article;
import techblograg.demo.domain.article.ArticleChunk;

import java.util.List;

public interface EmbeddingService {
    List<ArticleChunk> embed(Article article);
}