package techblograg.demo.vectorstore;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import techblograg.demo.domain.article.ArticleChunk;

import java.util.List;
import java.util.StringJoiner;

@Repository
@RequiredArgsConstructor
public class ChunkStore {

    private final JdbcTemplate jdbc;

    public void deleteByArticleId(Long articleId) {
        jdbc.update("DELETE FROM article_chunk WHERE article_id = ?", articleId);
    }

    public void save(Long articleId, List<String> texts, List<float[]> embeddings) {
        List<Object[]> batch = new java.util.ArrayList<>(texts.size());
        for (int i = 0; i < texts.size(); i++) {
            batch.add(new Object[]{articleId, i, texts.get(i), toVectorLiteral(embeddings.get(i))});
        }
        jdbc.batchUpdate("""
                INSERT INTO article_chunk (article_id, chunk_index, text, embedding)
                VALUES (?, ?, ?, ?::vector)
                """, batch);
    }

    /**
     * 코사인 거리(<=>) 오름차순 = 유사도 내림차순.
     * 임계값 필터를 걸지 않는 것은 의도적이다 — 점수 분포를 먼저 눈으로 확인해야
     * 이 데이터에서 유의미한 경계가 어디인지 알 수 있다.
     */
    public List<ArticleChunk> search(float[] query, int topK) {
        String q = toVectorLiteral(query);
        return jdbc.query("""
                        SELECT c.article_id, c.chunk_index, c.text,
                               a.source_id, a.title, a.url,
                               1 - (c.embedding <=> ?::vector) AS similarity
                        FROM article_chunk c
                        JOIN article a ON a.id = c.article_id
                        ORDER BY c.embedding <=> ?::vector
                        LIMIT ?
                        """,
                (rs, rowNum) -> new ArticleChunk(
                        rs.getLong("article_id"),
                        rs.getInt("chunk_index"),
                        rs.getString("text"),
                        rs.getString("source_id"),
                        rs.getString("title"),
                        rs.getString("url"),
                        rs.getDouble("similarity")),
                q, q, topK);
    }

    public long count() {
        Long n = jdbc.queryForObject("SELECT count(*) FROM article_chunk", Long.class);
        return n == null ? 0 : n;
    }

    /** pgvector 리터럴 형식: [0.1,0.2,0.3] */
    private String toVectorLiteral(float[] v) {
        StringJoiner sj = new StringJoiner(",", "[", "]");
        for (float f : v) sj.add(Float.toString(f));
        return sj.toString();
    }
}
