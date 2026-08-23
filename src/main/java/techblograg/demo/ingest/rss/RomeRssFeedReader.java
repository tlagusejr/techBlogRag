package techblograg.demo.ingest.rss;

import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Component;
import techblograg.demo.common.Texts;
import techblograg.demo.domain.article.IncomingArticle;
import techblograg.demo.domain.source.FeedSource;

import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.net.URLConnection;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Component
public class RomeRssFeedReader implements RssFeedReader {

    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int MAX_CONTENT_CHARS = 50_000;

    /** 기본 Java UA(Java/25)는 일부 블로그가 403으로 차단한다. */
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; techBlogRag/0.1; +https://github.com/tlagusejr/techBlogRag)";

    @Override
    public List<IncomingArticle> read(FeedSource source) {
        try {
            SyndFeed feed = fetch(source.url());
            return feed.getEntries().stream()
                    .map(entry -> toIncoming(entry, source))
                    .toList();
        } catch (Exception e) {
            throw new RuntimeException("Failed to read feed: " + source.url(), e);
        }
    }

    private SyndFeed fetch(String url) throws Exception {
        URLConnection conn = URI.create(url).toURL().openConnection();
        conn.setRequestProperty("User-Agent", USER_AGENT);
        // 타임아웃이 없으면 응답하지 않는 서버 하나가 인제스트 스레드를 무기한 붙잡는다.
        conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
        conn.setReadTimeout(READ_TIMEOUT_MS);

        String xml;
        // 인코딩 감지는 XmlReader에 맡기고, 문자로 읽은 뒤에 정리한다.
        // XmlReader(URL)/XmlReader(URLConnection)은 deprecated 이므로 스트림을 직접 넘기고,
        // 헤더 기반 charset 판별이 유지되도록 Content-Type을 같이 준다.
        try (InputStream in = conn.getInputStream();
             XmlReader reader = new XmlReader(in, conn.getContentType())) {
            StringWriter buffer = new StringWriter();
            reader.transferTo(buffer);
            // 일부 피드는 CDATA 안에 XML 1.0이 허용하지 않는 제어문자를 담아 보낸다.
            // (예: Medium 피드의 0x8) 그대로 파싱하면 피드 전체가 버려진다.
            xml = Texts.sanitize(buffer.toString());
        }
        return new SyndFeedInput().build(new StringReader(xml));
    }

    private IncomingArticle toIncoming(SyndEntry entry, FeedSource source) {
        String externalId = Optional.ofNullable(entry.getUri())
                .filter(s -> !s.isBlank())
                .orElse(entry.getLink());
        Instant published = toInstant(entry.getPublishedDate());
        Instant updated = toInstant(entry.getUpdatedDate());
        // Atom feed (예: Naver D2) 처럼 <published>가 없고 <updated>만 있는 경우
        // 정렬용 publishedAt을 잃지 않도록 폴백
        return new IncomingArticle(
                source.id(),
                externalId,
                entry.getLink(),
                Texts.sanitize(entry.getTitle()),
                Texts.sanitize(entry.getAuthor()),
                feedContent(entry),
                published != null ? published : updated,
                updated
        );
    }

    /**
     * 피드가 함께 실어 보낸 본문. 클라이언트 사이드 렌더링 사이트는 Jsoup으로 긁을 수 없어
     * (naver-d2, banksalad, Medium 계열) 스크랩 실패 시의 폴백으로 쓴다.
     * content:encoded 나 Atom <content> 가 있으면 그쪽이 description 보다 길다.
     */
    private String feedContent(SyndEntry entry) {
        String html = entry.getContents().stream()
                .map(SyndContent::getValue)
                .filter(v -> v != null && !v.isBlank())
                .findFirst()
                .orElseGet(() -> entry.getDescription() != null
                        ? entry.getDescription().getValue()
                        : null);
        if (html == null || html.isBlank()) return null;

        String text = Texts.sanitize(Jsoup.parse(html).text());
        if (text.isBlank()) return null;
        return text.length() > MAX_CONTENT_CHARS ? text.substring(0, MAX_CONTENT_CHARS) : text;
    }

    private Instant toInstant(Date date) {
        return date != null ? date.toInstant() : null;
    }
}
