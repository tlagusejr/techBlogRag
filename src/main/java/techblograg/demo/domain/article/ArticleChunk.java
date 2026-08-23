package techblograg.demo.domain.article;

/**
 * 유사도 검색 결과 한 건. 청크 본문과 인용에 필요한 원문 메타데이터를 함께 담는다.
 * 임베딩 벡터는 검색이 끝나면 쓸 일이 없으므로 싣지 않는다.
 */
public record ArticleChunk(
        Long articleId,
        int chunkIndex,
        String text,
        String sourceId,
        String title,
        String url,
        double similarity
) {
}
