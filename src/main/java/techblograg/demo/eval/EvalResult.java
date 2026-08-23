package techblograg.demo.eval;

import java.util.List;

/**
 * @param recallAt   k -> 상위 k개 안에 정답 글이 들어온 질문의 비율
 * @param mrr        정답이 나온 순위의 역수 평균. 1등이면 1.0, 5등이면 0.2, 못 찾으면 0
 * @param misses     정답을 전혀 찾지 못한 질문들. 개선 작업은 보통 여기서 시작한다
 */
public record EvalResult(
        int questions,
        int topK,
        List<RecallPoint> recallAt,
        double mrr,
        List<QuestionResult> details,
        List<String> misses
) {
    public record RecallPoint(int k, double recall) {
    }

    /**
     * @param rank 정답 글이 나온 순위(1부터). 못 찾았으면 0
     */
    public record QuestionResult(String question, int rank, double topScore, String topTitle) {
    }
}
