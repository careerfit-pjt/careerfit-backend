package com.careerfit.posting.dto;

/**
 * 다시 정리 한 번 돌린 결과 (3-03). 로그 · 테스트 확인용
 *
 * @param ruleOk  규칙으로 정리됨 (parse_status = rule_ok)
 * @param failed  본문이 비었거나 요건을 못 찾음 (parse_status = failed)
 * @param skipped 정리하는 사이 본문이 바뀌어 저장 안 함 (pending 그대로, 다음에 다시)
 * @param errors  AI 서버 호출 · 저장 실패 (pending 그대로, 다음에 다시)
 */
public record ParseSummary(int ruleOk, int failed, int skipped, int errors) {

    public int total() {
        return ruleOk + failed + skipped + errors;
    }
}
