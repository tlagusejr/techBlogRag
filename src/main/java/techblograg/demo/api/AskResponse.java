package techblograg.demo.api;

import java.util.List;

/**
 * @param grounded 수집된 글에 근거한 답변이면 true.
 *                 false면 검색 결과가 없어 LLM의 일반 지식으로 답한 것이므로
 *                 출처가 없고, 클라이언트는 이를 구분해 표시해야 한다.
 */
public record AskResponse(String answer, List<SourceRef> sources, boolean grounded) {
    /** index는 답변 본문의 [[n]] 표기와 대응한다. */
    public record SourceRef(int index, String sourceId, String title, String url) {
    }
}
