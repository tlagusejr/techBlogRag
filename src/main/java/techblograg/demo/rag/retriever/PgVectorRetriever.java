package techblograg.demo.rag.retriever;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import techblograg.demo.domain.article.ArticleChunk;
import techblograg.demo.embedding.EmbeddingClient;
import techblograg.demo.vectorstore.ChunkStore;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PgVectorRetriever implements Retriever {

    private final EmbeddingClient embeddingClient;
    private final ChunkStore chunkStore;

    @Override
    public List<ArticleChunk> retrieve(String query, int topK) {
        // 문서를 색인할 때와 반드시 같은 모델로 임베딩해야 한다.
        float[] queryVector = embeddingClient.embed(List.of(query)).getFirst();
        return chunkStore.search(queryVector, topK);
    }
}
