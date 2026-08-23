package techblograg.demo.embedding;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;


@Slf4j
@Component
public class EmbeddingClient {

    /** article_chunk.embedding 의 vector(1536) 과 반드시 일치해야 한다. */
    public static final int DIMENSIONS = 1536;
    private static final String MODEL = "text-embedding-3-small";

    private final RestClient client;

    public EmbeddingClient(@Value("${spring.ai.openai.api-key}") String apiKey) {
        this.client = RestClient.builder()
                .baseUrl("https://api.openai.com/v1")
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
    }

    /**
     * 입력 순서와 같은 순서로 벡터를 돌려준다.
     */
    public List<float[]> embed(List<String> texts) {
        if (texts.isEmpty()) return List.of();

        Response res = client.post()
                .uri("/embeddings")
                .body(new Request(MODEL, texts))
                .retrieve()
                .body(Response.class);

        // OpenAI가 순서를 보장한다고 명시하지 않으므로 index로 정렬한다
        List<float[]> vectors = Objects.requireNonNull(res).data().stream()
                .sorted(Comparator.comparingInt(Item::index))
                .map(Item::embedding)
                .toList();

        // 차원이 어긋나면 INSERT 시점에 알아보기 힘든 에러로 터지므로 여기서 먼저 잡는다
        int actual = vectors.getFirst().length;
        if (actual != DIMENSIONS) {
            throw new IllegalStateException(
                    "임베딩 차원 불일치: 스키마는 %d인데 %s 모델이 %d를 반환했습니다"
                            .formatted(DIMENSIONS, MODEL, actual));
        }
        return vectors;
    }

    private record Request(String model, List<String> input) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Response(List<Item> data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Item(int index, float[] embedding) {}
}
