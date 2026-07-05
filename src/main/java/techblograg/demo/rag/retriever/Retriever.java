package techblograg.demo.rag.retriever;

import techblograg.demo.domain.article.ArticleChunk;

import java.util.List;

public interface Retriever {
    List<ArticleChunk> retrieve(String query, int topK);
}