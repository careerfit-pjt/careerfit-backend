package com.careerfit.posting.dto;

import java.util.Arrays;
import java.util.Set;

/**
 * 마감 방식 (사람인 close-type). API 응답은 명세대로 코드 '1'~'4' 로 내보낸다.
 * DB 에는 수집 데이터에 따라 코드('1') 또는 이름('마감일')이 들어 있을 수 있어서, 둘 다 코드로 맞춘다.
 */
public enum CloseType {

    DEADLINE("1", Set.of("마감일", "접수마감일")),
    UNTIL_HIRED("2", Set.of("채용시", "채용시마감")),
    ALWAYS("3", Set.of("상시", "상시채용")),
    ANYTIME("4", Set.of("수시", "수시채용"));

    private final String code;
    private final Set<String> names;

    CloseType(String code, Set<String> names) {
        this.code = code;
        this.names = names;
    }

    public String code() {
        return code;
    }

    /** 저장된 값(코드나 이름) → 명세 코드. 비었거나 모르는 값이면 null */
    public static String toCode(String stored) {
        if (stored == null || stored.isBlank()) {
            return null;
        }
        String value = stored.replace(" ", "");
        return Arrays.stream(values())
                .filter(type -> type.code.equals(value) || type.names.contains(value))
                .map(CloseType::code)
                .findFirst()
                .orElse(null);
    }
}
