package techblograg.demo.ingest;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import techblograg.demo.domain.article.ArticleEntity;
import techblograg.demo.domain.article.ArticleRepository;
import techblograg.demo.embedding.EmbeddingClient;
import techblograg.demo.ingest.chunk.TextChunker;
import techblograg.demo.vectorstore.ChunkStore;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleIndexer {

    private final TextChunker chunker;
    private final EmbeddingClient embeddingClient;
    private final ChunkStore chunkStore;
    private final ArticleRepository articleRepository;

    private final AtomicBoolean running = new AtomicBoolean(false);

    public boolean isRunning() {
        return running.get();
    }

    /**
     * 본문이 있고 아직 색인되지 않은(또는 본문이 바뀐) 글을 전부 색인한다.
     * 인제스트 루프와 분리해 둔 이유: 스크래핑과 임베딩이 한 루프에서 돌면
     * 어느 쪽이 느린지 구분이 안 되고, 재색인만 따로 돌릴 수도 없다.
     */
    public IndexResult indexAll() {
        if (!running.compareAndSet(false, true)) {
            log.info("Indexing already in progress — skipping trigger");
            return new IndexResult(false, 0, 0, 0);
        }
        try {
            List<ArticleEntity> targets = articleRepository.findNeedingIndex();
            if (targets.isEmpty()) {
                log.debug("Nothing to index");
                return new IndexResult(true, 0, 0, 0);
            }

            int indexed = 0, skipped = 0, chunks = 0;
            for (ArticleEntity article : targets) {
                try {
                    int n = index(article);
                    if (n > 0) {
                        indexed++;
                        chunks += n;
                    } else {
                        skipped++;
                    }
                } catch (Exception e) {
                    skipped++;
                    log.warn("Indexing failed for article {} ({})",
                            article.getId(), article.getUrl(), e);
                }
            }
            log.info("Indexing complete: indexed={}, skipped={}, chunks={}, total={}",
                    indexed, skipped, chunks, chunkStore.count());
            return new IndexResult(true, indexed, skipped, chunks);
        } finally {
            running.set(false);
        }
    }

    /** @return 저장한 청크 수. 색인을 건너뛰었으면 0. */
    @Transactional
    public int index(ArticleEntity article) {
        if (article.getContent() == null || article.getContent().isBlank()) return 0;

        // 본문이 그대로면 다시 임베딩하지 않는다 — 돈과 시간이 든다.
        if (article.getContentHash() != null
                && article.getContentHash().equals(article.getIndexedHash())) {
            return 0;
        }

        List<String> texts = chunker.split(article.getContent());
        if (texts.isEmpty()) return 0;

        List<float[]> vectors = embeddingClient.embed(texts);

        // 멱등성: 같은 글을 두 번 색인해도 청크가 두 벌 생기지 않도록
        // 기존 청크를 먼저 지우고 새로 넣는다.
        chunkStore.deleteByArticleId(article.getId());
        chunkStore.save(article.getId(), texts, vectors);

        article.setIndexedHash(article.getContentHash());
        articleRepository.save(article);

        log.debug("Indexed article {} into {} chunks", article.getId(), texts.size());
        return texts.size();
    }

    public record IndexResult(boolean started, int indexed, int skipped, int chunks) {
    }
}
