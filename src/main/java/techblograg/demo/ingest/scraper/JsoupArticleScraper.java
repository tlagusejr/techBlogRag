package techblograg.demo.ingest.scraper;

import lombok.extern.slf4j.Slf4j;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;
import techblograg.demo.common.Texts;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class JsoupArticleScraper implements ArticleScraper {

    private static final int HTTP_OK = 200;
    private static final int TIMEOUT_MS = 8_000;
    private static final int MAX_CONTENT_CHARS = 50_000;
    /** 이보다 짧으면 본문이 아니라 껍데기를 잡은 것으로 본다. */
    private static final int MIN_CONTENT_CHARS = 500;
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; techBlogRag/0.1; +https://github.com/tlagusejr/techBlogRag)";

    private static final Map<String, List<String>> SITE_SELECTORS = Map.of(
            // .content-article 이 실제 본문. article/main 은 제목과 "← Back to Blog" 네비게이션만
            // 담은 껍데기라 200자짜리 쓰레기가 저장됐다.
            "kakao",    List.of(".content-article", ".inner_content", "article", "main"),
            "woowahan", List.of("article.post", ".entry-content", ".post-content"),
            "naver-d2", List.of(".post_ct", ".con_view", ".article-content", "main"),
            "toss",     List.of("article", "main")
    );

    private static final List<String> FALLBACK_SELECTORS =
            List.of("article", "main", ".content", ".article", ".post");

    @Override
    public String extractContent(String url, String sourceId) {
        try {
            Connection conn = Jsoup.connect(url)
                    .userAgent(USER_AGENT)
                    .timeout(TIMEOUT_MS)
                    .followRedirects(true)
                    .ignoreHttpErrors(true);
            Document doc = conn.get();

            // ignoreHttpErrors(true) 이므로 4xx/5xx도 파싱된다.
            // 상태 코드를 확인하지 않으면 에러 페이지 본문이 기사 내용으로 저장된다.
            int status = conn.response().statusCode();
            if (status != HTTP_OK) {
                log.warn("Scrape skipped for {} ({}): HTTP {}", url, sourceId, status);
                return null;
            }

            Element el = firstMatch(doc, SITE_SELECTORS.getOrDefault(sourceId, List.of()));
            if (el == null) el = firstMatch(doc, FALLBACK_SELECTORS);
            if (el == null) {
                log.debug("No content element matched for {} ({})", url, sourceId);
                return null;
            }
            // 외부 HTML에는 NUL 같은 제어문자가 섞여 들어올 수 있고,
            // 그대로 저장하면 Postgres INSERT가 통째로 실패한다.
            String text = Texts.sanitize(el.text());
            // 셀렉터가 네비게이션이나 껍데기 요소를 잡으면 짧은 쓰레기가 나온다.
            // 이걸 본문으로 저장하면 벡터 스토어에 노이즈가 쌓이므로 실패로 처리한다.
            if (text.length() < MIN_CONTENT_CHARS) {
                log.debug("Scraped text too short ({} chars) for {} ({})",
                        text.length(), url, sourceId);
                return null;
            }
            return text.length() > MAX_CONTENT_CHARS
                    ? text.substring(0, MAX_CONTENT_CHARS)
                    : text;
        } catch (Exception e) {
            log.warn("Scrape failed for {} ({}): {}", url, sourceId, e.getMessage());
            return null;
        }
    }

    private Element firstMatch(Document doc, List<String> selectors) {
        for (String selector : selectors) {
            Element el = doc.selectFirst(selector);
            if (el != null) return el;
        }
        return null;
    }
}
