package techblograg.demo.common;

import java.util.regex.Pattern;

public final class Texts {

    /**
     * NUL(0x00)을 비롯한 제어문자. Postgres의 text 타입은 NUL을 저장할 수 없어
     * 하나라도 섞이면 INSERT 전체가 "invalid byte sequence for encoding UTF8" 로 실패한다.
     * 탭·개행·캐리지리턴은 정상적인 본문에도 나타나므로 남긴다.
     */
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\t\n\r]]");

    private Texts() {
    }

    /** 외부에서 들어온 텍스트를 DB에 넣기 전에 정리한다. */
    public static String sanitize(String text) {
        if (text == null) return null;
        return CONTROL_CHARS.matcher(text).replaceAll("");
    }
}
