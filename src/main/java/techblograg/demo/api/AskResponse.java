package techblograg.demo.api;

import java.util.List;

public record AskResponse(String answer, List<SourceRef> sources) {
    public record SourceRef(String sourceId, String title, String url) {
    }
}
