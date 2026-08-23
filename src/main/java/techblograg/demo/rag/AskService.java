package techblograg.demo.rag;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import techblograg.demo.api.AskResponse;
import techblograg.demo.domain.article.ArticleChunk;
import techblograg.demo.rag.retriever.Retriever;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AskService {

    /** 1차로 넉넉히 가져온 뒤 아래 규칙들로 좁힌다. */
    private static final int CANDIDATE_TOP_K = 24;

    /**
     * 실측으로 정한 값. 이 코퍼스에서 관련 있는 청크는 0.38 이상, 무관한 질문은 0.30 이하로 나왔다.
     * 추측으로 0.7 같은 값을 넣으면 최고점이 0.5대라 아무것도 통과하지 못한다.
     * 데이터가 바뀌면 /api/debug/search 로 분포를 다시 확인할 것.
     */
    private static final double SIMILARITY_THRESHOLD = 0.35;

    /** 한 글이 컨텍스트를 독점하지 않도록 제한한다. */
    private static final int MAX_CHUNKS_PER_ARTICLE = 2;
    private static final int MAX_ARTICLES = 6;

    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[\\[(\\d+)]]");

    /** 검색 결과가 없을 때 쓰는 프롬프트. 일반 AI 어시스턴트로서 그냥 답한다. */
    private static final String CHAT_PROMPT = """
            당신은 국내 개발자 기술 블로그를 모아 보여주는 서비스의 어시스턴트입니다.
            사용자와 자연스럽게 대화하고, 질문에는 아는 만큼 도움이 되게 답하세요.

            규칙:
            - 한국어로 간결하게 답하세요.
            - 확실하지 않은 것은 단정하지 말고 모른다고 하세요.
            - 인용할 출처가 없으므로 [[번호]] 표기는 쓰지 마세요.
            """;

    private final Retriever retriever;
    private final ChatClient chatClient;

    public AskResponse ask(String query) {
        List<ArticleChunk> hits = retriever.retrieve(query, CANDIDATE_TOP_K).stream()
                .filter(c -> c.similarity() >= SIMILARITY_THRESHOLD)
                .toList();

        // 검색 결과가 없으면 일반 대화로 넘어간다.
        // 다만 이 답변은 수집된 글에 근거하지 않으므로 grounded=false 로 구분해 내려보낸다.
        if (hits.isEmpty()) {
            log.info("No chunk passed threshold {} — falling back to chat: {}",
                    SIMILARITY_THRESHOLD, query);
            return generate(CHAT_PROMPT, query, List.of(), false);
        }

        List<Source> sources = groupByArticle(hits);
        AskResponse answer = generate(buildSystemPrompt(sources), query, sources, true);

        // 임계값은 넘겼지만 실제로는 질문과 무관했던 경우.
        // 모델이 하나도 인용하지 않았다는 것이 곧 "쓸 만한 문서가 없었다"는 신호다.
        // 임계값을 올려서 막으려 하면 조금 더 높은 점수의 무관한 청크에 또 뚫린다.
        // grounded()가 false면 LLM 호출 자체가 실패한 것이므로 재시도하지 않는다.
        if (answer.grounded() && answer.sources().isEmpty()) {
            log.info("Retrieved chunks were not usable — falling back to chat: {}", query);
            return generate(CHAT_PROMPT, query, List.of(), false);
        }
        return answer;
    }

    private AskResponse generate(String systemPrompt, String query,
                                 List<Source> sources, boolean grounded) {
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
                    List.of(), false);
        }

        return new AskResponse(
                answer,
                grounded ? extractCitedSources(answer, sources) : List.of(),
                grounded);
    }

    /**
     * 같은 글의 여러 청크를 하나로 묶고, 글 단위로 번호를 매긴다.
     * 인용 단위가 청크가 아니라 글이어야 사용자에게 보여줄 링크가 나온다.
     */
    private List<Source> groupByArticle(List<ArticleChunk> hits) {
        Map<Long, Source> byArticle = new LinkedHashMap<>();   // 유사도 순서 유지
        for (ArticleChunk c : hits) {
            Source s = byArticle.computeIfAbsent(c.articleId(),
                    id -> new Source(c.sourceId(), c.title(), c.url(), new ArrayList<>()));
            if (s.texts().size() < MAX_CHUNKS_PER_ARTICLE) {
                s.texts().add(c.text());
            }
        }
        return byArticle.values().stream().limit(MAX_ARTICLES).toList();
    }

    private String buildSystemPrompt(List<Source> sources) {
        String context = java.util.stream.IntStream.range(0, sources.size())
                .mapToObj(i -> {
                    Source s = sources.get(i);
                    return "[[%d]] (%s) %s\n%s".formatted(
                            i + 1, s.sourceId(), s.title(),
                            s.texts().stream()
                                    .map(t -> "    " + t)
                                    .collect(Collectors.joining("\n")));
                })
                .collect(Collectors.joining("\n\n"));

        return """
                당신은 국내 개발자 기술 블로그 큐레이션 어시스턴트입니다.
                아래 검색된 자료만 참고해 사용자 질문에 한국어로 답하세요.

                규칙:
                - 자료에 없는 내용은 지어내지 마세요.
                - 참고한 글은 반드시 [[번호]] 형식으로 표기하세요. 예: "[[1]]", "[[2]]와 [[3]]"
                - 자료에서 답을 찾을 수 없으면 그 사실을 솔직히 말하세요.

                === 검색된 자료 ===
                %s
                """.formatted(context);
    }

    /**
     * 구분자로 [[n]]을 쓰는 이유: 예전에 쓰던 #n 은 본문의 "#404 에러" 같은 표현까지
     * 인용으로 오인했다. 이중 대괄호는 일반 문장에 거의 등장하지 않는다.
     */
    private List<AskResponse.SourceRef> extractCitedSources(String answer, List<Source> sources) {
        java.util.Set<Integer> cited = new java.util.LinkedHashSet<>();
        Matcher m = CITATION_PATTERN.matcher(answer);
        while (m.find()) {
            int idx = Integer.parseInt(m.group(1));
            if (idx >= 1 && idx <= sources.size()) cited.add(idx);
        }
        return cited.stream()
                .map(i -> {
                    Source s = sources.get(i - 1);
                    return new AskResponse.SourceRef(i, s.sourceId(), s.title(), s.url());
                })
                .toList();
    }

    private record Source(String sourceId, String title, String url, List<String> texts) {
    }
}
