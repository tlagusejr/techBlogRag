package techblograg.demo.api;

import java.util.List;

public record AskResponse(String answer, List<SourceRef> sources) {
    /** index는 답변 본문의 [[n]] 표기와 대응한다. */
    public record SourceRef(int index, String sourceId, String title, String url) {
    }
}
