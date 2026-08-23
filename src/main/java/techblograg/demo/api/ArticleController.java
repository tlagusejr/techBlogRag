package techblograg.demo.api;

import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.domain.article.ArticleRepository;
import techblograg.demo.domain.article.ArticleSummary;

// 클래스에 @Validated를 붙이면 ConstraintViolationException이 500으로 매핑된다.
// 어노테이션만 두면 Spring MVC 내장 메서드 검증이 동작해 잘못된 파라미터가 400이 된다.
@RestController
@RequestMapping("/api/articles")
@RequiredArgsConstructor
public class ArticleController {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final ArticleRepository articleRepository;

    @GetMapping
    public PageResponse<ArticleSummary> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_SIZE) @Min(1) int size) {
        // 클라이언트가 size=100000 같은 값을 보내 전체 테이블을 끌어가지 못하도록 상한을 건다.
        int capped = Math.min(size, MAX_SIZE);
        return PageResponse.from(articleRepository.findSummaries(PageRequest.of(page, capped)));
    }
}
