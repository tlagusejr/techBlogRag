package techblograg.demo.api;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.rag.retriever.Retriever;

import java.util.List;
import java.util.Map;

/**
 * 검색 품질을 눈으로 확인하기 위한 임시 엔드포인트.
 * 임계값을 추측으로 정하지 않으려면 실제 점수 분포를 먼저 봐야 한다.
 */
@RestController
@RequestMapping("/api/debug")
@RequiredArgsConstructor
public class RagDebugController {

    private static final int PREVIEW_CHARS = 120;

    private final Retriever retriever;

    @GetMapping("/search")
    public List<Map<String, Object>> search(
            @RequestParam String q,
            @RequestParam(defaultValue = "20") @Min(1) int topK) {

        return retriever.retrieve(q, topK).stream()
                .map(c -> Map.<String, Object>of(
                        "similarity", Math.round(c.similarity() * 1000) / 1000.0,
                        "sourceId", c.sourceId(),
                        "title", c.title(),
                        "chunkIndex", c.chunkIndex(),
                        "preview", c.text().length() > PREVIEW_CHARS
                                ? c.text().substring(0, PREVIEW_CHARS) + "…"
                                : c.text()))
                .toList();
    }
}
