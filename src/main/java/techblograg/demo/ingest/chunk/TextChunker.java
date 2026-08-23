package techblograg.demo.ingest.chunk;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TextChunker {

    private static final int CHUNK_CHAR = 700;      // 한국어 기준 대략 400~500 토큰
    private static final int OVERLAP_CHARS = 100;

    public List<String> split(String text) {
        if (text == null || text.isBlank()) return List.of();

        List<String> chunks = new ArrayList<>();
        List<String> cur = new ArrayList<>();
        int curLen = 0;

        for (String unit : sentences(text)) {
            if (unit.isBlank()) continue;

            // 한 문장이 청크보다 길면 그대로 잘라 넣는다.
            // 이 처리가 없으면 아래 오버랩 로직에서 cur이 줄어들지 않아 무한히 커진다.
            if (unit.length() > CHUNK_CHAR) {
                if (!cur.isEmpty()) {
                    chunks.add(String.join(" ", cur));
                    cur.clear();
                    curLen = 0;
                }
                for (int i = 0; i < unit.length(); i += CHUNK_CHAR) {
                    chunks.add(unit.substring(i, Math.min(i + CHUNK_CHAR, unit.length())));
                }
                continue;
            }

            if (curLen + unit.length() > CHUNK_CHAR && !cur.isEmpty()) {
                chunks.add(String.join(" ", cur));

                // 오버랩: 뒤에서부터 OVERLAP_CHARS 만큼을 다음 청크의 앞부분으로 넘긴다.
                // 청크 경계에서 문맥이 끊기는 것을 막기 위함.
                List<String> carry = new ArrayList<>();
                int carryLen = 0;
                for (int i = cur.size() - 1; i >= 0 && carryLen < OVERLAP_CHARS; i--) {
                    carry.addFirst(cur.get(i));
                    carryLen += cur.get(i).length();
                }
                cur = carry;
                curLen = carryLen;
            }

            cur.add(unit);
            curLen += unit.length();
        }

        if (!cur.isEmpty()) chunks.add(String.join(" ", cur));
        return chunks;
    }

    private List<String> sentences(String text) {
        return List.of(text.strip().split("(?<=[.!?。])\\s+|\\n+"));
    }
}
