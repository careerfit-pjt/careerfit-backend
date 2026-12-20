package com.careerfit.global.code;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 코드표 한 줄. 지역은 parent_code(시·도 코드), 직무 · 업종은 group_code · group_name(분야)이 있고
 * 나머지 종류는 code · name 만 있다. 없는 칸은 응답에서 뺀다.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CodeItem(
        String code,
        String name,
        String parentCode,
        String groupCode,
        String groupName
) {
}
