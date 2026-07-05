package techblograg.demo.api;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.rag.AskService;

@RestController
@RequestMapping("/api/rag")
@RequiredArgsConstructor
public class RagController {

    private final AskService askService;

    @GetMapping("/ask")
    public AskResponse ask(@RequestParam String q) {
        return askService.ask(q);
    }
}
