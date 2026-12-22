package com.careerfit.global.aiclient;

import java.util.List;

/**
 * AI 서버 /resume/parse 결과 (3-04).
 * status 가 FAILED 면 items 는 비어 있고 reason 에 이유가 있다.
 * - AI 서버가 준 이유: unreadable(깨짐 · 암호), no_text(스캔), no_items(이력서 줄 없음)
 * - 백엔드가 붙이는 이유: ai_unavailable(꺼짐 · 시간 초과 · 5xx · 이상한 답)
 */
public record ResumeParseResult(Status status, String reason, List<Item> items) {

    public enum Status { OK, FAILED }

    public record Item(String type, String content) {
    }

    public static ResumeParseResult ok(List<Item> items) {
        return new ResumeParseResult(Status.OK, null, List.copyOf(items));
    }

    public static ResumeParseResult failed(String reason) {
        return new ResumeParseResult(Status.FAILED, reason, List.of());
    }
}
