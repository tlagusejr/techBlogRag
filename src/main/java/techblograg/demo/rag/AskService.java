package techblograg.demo.rag;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import techblograg.demo.api.AskResponse;
import techblograg.demo.domain.article.Article;
import techblograg.demo.domain.article.ArticleEntity;
import techblograg.demo.domain.article.ArticleRepository;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class AskService {

    private static final int MAX_CONTEXT_ARTICLES = 40;
    private static final Pattern CITATION_PATTERN = Pattern.compile("#(\\d+)");

    private final ArticleRepository articleRepository;
    private final ChatClient chatClient;

    public AskResponse ask(String query) {
        List<Article> context = articleRepository
                .findBy(Sort.by(Sort.Direction.DESC, "publishedAt"),
                        Limit.of(MAX_CONTEXT_ARTICLES))
                .stream()
                .map(ArticleEntity::toApi)
                .toList();

        if (context.isEmpty()) {
            return new AskResponse("아직 수집된 글이 없어서 답변할 수 없습니다.", List.of());
        }

        String systemPrompt = buildSystemPrompt(context);

        String answer;
        try {
            answer = chatClient.prompt()
                    .system(systemPrompt)
                    .user(query)
                    .call()
                    .content();
        } catch (Exception e) {
            log.warn("OpenAI call failed", e);
            return new AskResponse(
                    "AI 응답 생성 실패: " + e.getMessage()
                            + "\n\n(SPRING_AI_OPENAI_API_KEY 환경변수가 유효한지 확인해주세요.)",
                    List.of()
            );
        }

        return new AskResponse(answer, extractCitedSources(answer, context));
    }

    private static final int EXCERPT_CHARS = 300;

    private String buildSystemPrompt(List<Article> context) {
        String articleList = IntStream.range(0, context.size())
                .mapToObj(i -> formatArticle(i + 1, context.get(i)))
                .collect(Collectors.joining("\n\n"));

        return """
                당신은 국내 개발자 기술 블로그 큐레이션 어시스턴트입니다.
                아래 최근 게시글 목록만 참고해 사용자 질문에 한국어로 답하세요.

                규칙:
                - 목록에 없는 정보는 지어내지 마세요.
                - 참고한 글은 반드시 #번호 형식으로 표기하세요. 예: "#3", "#7과 #12"
                - 목록에서 답을 찾을 수 없으면 그 사실을 솔직히 말하세요.

                === 최근 글 목록 ===
                %s
                """.formatted(articleList);
    }

    private String formatArticle(int index, Article a) {
        String header = "#%d [%s] %s — %s".formatted(index, a.sourceId(), a.title(), a.url());
        if (a.content() == null || a.content().isBlank()) return header;
        String excerpt = a.content().length() > EXCERPT_CHARS
                ? a.content().substring(0, EXCERPT_CHARS) + "…"
                : a.content();
        return header + "\n   요약: " + excerpt;
    }

    private List<AskResponse.SourceRef> extractCitedSources(String answer, List<Article> context) {
        Set<Integer> cited = new LinkedHashSet<>();
        Matcher m = CITATION_PATTERN.matcher(answer);
        while (m.find()) {
            int idx = Integer.parseInt(m.group(1));
            if (idx >= 1 && idx <= context.size()) {
                cited.add(idx);
            }
        }
        return cited.stream()
                .map(i -> context.get(i - 1))
                .map(a -> new AskResponse.SourceRef(a.sourceId(), a.title(), a.url()))
                .toList();
    }
}
