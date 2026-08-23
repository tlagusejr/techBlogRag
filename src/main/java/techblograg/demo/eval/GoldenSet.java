package techblograg.demo.eval;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GoldenSet(List<Question> questions) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Question(String q, List<String> expected) {
    }
}
