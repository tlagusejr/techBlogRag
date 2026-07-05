package techblograg.demo.vectorstore;

import techblograg.demo.domain.article.ArticleChunk;

import java.util.List;

public interface VectorStore {
    void save(List<ArticleChunk> chunks);

    List<ArticleChunk> search(float[] queryEmbedding, int topK);
}