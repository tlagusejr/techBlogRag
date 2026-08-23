package techblograg.demo.eval;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import techblograg.demo.domain.article.ArticleChunk;
import techblograg.demo.rag.retriever.Retriever;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 검색 단계만 평가한다. 생성(답변)은 보지 않는다.
 * 둘을 섞으면 답변이 나쁠 때 검색이 문제인지 프롬프트가 문제인지 구분할 수 없다.
 */
@Slf4j
@Service
public class RetrievalEvaluator {

    private static final List<Integer> RECALL_POINTS = List.of(1, 3, 5, 10);

    private final Retriever retriever;
    private final GoldenSet goldenSet;

    public RetrievalEvaluator(Retriever retriever) throws IOException {
        this.retriever = retriever;
        // 골든셋 하나 읽는 데 컨테이너의 ObjectMapper 빈에 의존할 이유가 없다.
        try (InputStream in = new ClassPathResource("eval/golden-set.json").getInputStream()) {
            this.goldenSet = new ObjectMapper().readValue(in, GoldenSet.class);
        }
    }

    public EvalResult run(int topK) {
        List<EvalResult.QuestionResult> details = new ArrayList<>();
        List<String> misses = new ArrayList<>();
        double mrrSum = 0;

        for (GoldenSet.Question question : goldenSet.questions()) {
            List<ArticleChunk> hits = retriever.retrieve(question.q(), topK);

            // 같은 글의 청크가 여러 개 걸리므로 글 단위로 접어서 순위를 매긴다.
            // 검색 단위는 청크지만 사용자가 받는 결과는 글이기 때문이다.
            List<String> rankedUrls = new ArrayList<>(
                    new LinkedHashSet<>(hits.stream().map(ArticleChunk::url).toList()));

            Set<String> expected = Set.copyOf(question.expected());
            int rank = 0;
            for (int i = 0; i < rankedUrls.size(); i++) {
                if (expected.contains(rankedUrls.get(i))) {
                    rank = i + 1;
                    break;
                }
            }

            if (rank > 0) {
                mrrSum += 1.0 / rank;
            } else {
                misses.add(question.q());
            }

            details.add(new EvalResult.QuestionResult(
                    question.q(),
                    rank,
                    hits.isEmpty() ? 0 : round(hits.getFirst().similarity()),
                    hits.isEmpty() ? "(결과 없음)" : hits.getFirst().title()));
        }

        int n = goldenSet.questions().size();
        List<EvalResult.RecallPoint> recalls = RECALL_POINTS.stream()
                .filter(k -> k <= topK)
                .map(k -> new EvalResult.RecallPoint(k, round(recallAt(details, k, n))))
                .toList();

        EvalResult result = new EvalResult(n, topK, recalls, round(mrrSum / n), details, misses);
        log.info("Eval: questions={}, MRR={}, recall={}, misses={}",
                n, result.mrr(), recalls, misses.size());
        return result;
    }

    private double recallAt(List<EvalResult.QuestionResult> details, int k, int total) {
        long hit = details.stream().filter(d -> d.rank() > 0 && d.rank() <= k).count();
        return (double) hit / total;
    }

    private double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
