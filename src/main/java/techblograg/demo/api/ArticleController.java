package techblograg.demo.api;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import techblograg.demo.domain.article.Article;
import techblograg.demo.domain.article.ArticleEntity;
import techblograg.demo.domain.article.ArticleRepository;

import java.util.Comparator;
import java.util.List;

@RestController
@RequestMapping("/api/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleRepository articleRepository;

    @GetMapping
    public List<Article> list() {
        return articleRepository.findAll(Sort.by(Sort.Direction.DESC, "publishedAt"))
                .stream()
                .sorted(Comparator.comparing(
                        ArticleEntity::getPublishedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(ArticleEntity::toApi)
                .toList();
    }
}
