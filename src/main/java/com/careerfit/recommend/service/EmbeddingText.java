package com.careerfit.recommend.service;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 무엇을 좌표로 바꿀지 정하는 규칙 (4-02).
 * 규칙을 바꾸면 예전 좌표와 섞이지 않게 그 칸을 NULL 로 비워서 전부 다시 채워야 한다.
 */
public final class EmbeddingText {

    /** AI 서버 POST /embed 가 받는 최대 글자 수 */
    static final int MAX_LENGTH = 8_000;

    private static final String YEAR = "(?<!\\d)(?:19|20)\\d{2}";
    private static final String MONTH_DAY = "\\s?[./년-]\\s?(?:1[0-2]|0?[1-9])(?!\\d)(?:\\s?[./월-]\\s?(?:3[01]|[12]\\d|0?[1-9])(?!\\d))?\\s?[월일]?\\.?";
    private static final String DATE = YEAR + MONTH_DAY;
    private static final String DASH = "\\s*[~∼～–—-]\\s*";
    private static final String END = "(?:" + DATE + "|현재|재직\\s?중|재학\\s?중|(?i:present|now|current))";

    /** "2020.03 ~ 2026.02", "2020.04 ~ 현재", "(2024.12)", "2018 ~ 2022", "(2018)" */
    private static final Pattern DATES = Pattern.compile(
            "\\(\\s*" + DATE + "(?:" + DASH + END + "?)?\\s*\\)"
                    + "|" + DATE + "(?:" + DASH + END + "|\\s*[~∼～](?=\\s|$))?"
                    + "|" + YEAR + "년?" + DASH + "(?:" + YEAR + "년?(?!\\d)|현재|(?i:present|now|current))"
                    + "|\\(\\s*" + YEAR + "년?\\s*\\)");

    private EmbeddingText() {
    }

    /** 이력서 한 줄. 날짜가 있으면 "경력 3년 이상" · "근무 시간" 같은 요건 쪽으로 좌표가 끌려가서 뺀다 */
    public static String resumeLine(String content) {
        String withoutDates = DATES.matcher(content).replaceAll(" ").replaceAll("\\s+", " ").strip();
        // 날짜만 있던 줄은 뺄 게 아니라 그대로 쓴다 (좌표가 빈 줄로 남지 않게)
        return hasLetter(withoutDates) ? limit(withoutDates) : limit(content);
    }

    /** 이력서 요약 = 줄 전부 */
    public static String resume(List<String> contents) {
        return joinLines(contents.stream().map(EmbeddingText::resumeLine));
    }

    /**
     * 부문 요약 = 공고 제목 · 부문 이름 · 키워드. 요건 문장은 넣지 않는다.
     * 본문이 있는 공고만 요건이 있어서(809건 중 167건), 넣으면 내용보다 본문이 있는지에 따라 가까워진다.
     * 요건은 줄마다 따로 좌표가 있어 이력서 줄과 비교할 때 쓴다
     */
    public static String position(String title, String name, String keywords) {
        return joinLines(Stream.of(title, name, keywords));
    }

    /** 가입 폼 = 희망 직무 · 기술 · 자격증 · 희망 업종 이름. 지역 · 고용 형태 · 학력 · 경력은 값끼리 바로 비교하므로 뺀다 */
    public static String profile(List<String> roles, List<String> skills, List<String> certificates,
                                 List<String> industries) {
        return joinLines(Stream.of(roles, skills, certificates, industries).map(names -> String.join(", ", names)));
    }

    /** 요건 한 줄 등 그대로 쓰는 글자. 너무 길면 앞부분만 */
    public static String limit(String text) {
        String stripped = text.strip();
        if (stripped.length() <= MAX_LENGTH) {
            return stripped;
        }
        // 이모지처럼 두 칸짜리 글자가 반으로 잘리지 않게
        int end = Character.isHighSurrogate(stripped.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
        return stripped.substring(0, end);
    }

    /** 빈 줄 · 같은 줄(제목 = 부문 이름)은 한 번만 */
    private static String joinLines(Stream<String> lines) {
        return limit(lines
                .filter(line -> line != null && !line.isBlank())
                .map(String::strip)
                .distinct()
                .collect(Collectors.joining("\n")));
    }

    private static boolean hasLetter(String text) {
        return text.codePoints().anyMatch(Character::isLetterOrDigit);
    }
}
