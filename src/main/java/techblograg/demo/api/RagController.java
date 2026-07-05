package techblograg.demo.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rag")
public class RagController {

    @GetMapping("/ask")
    public String ask(@RequestParam String q) {
        // TODO: Retriever + AnswerGenerator 조합
        return "not implemented yet: " + q;
    }
}