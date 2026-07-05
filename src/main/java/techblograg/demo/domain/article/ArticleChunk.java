package techblograg.demo.domain.article;

public record ArticleChunk(
        String id,
        String articleId,
        int chunkIndex,
        String text,
        float[] embedding
) {
}