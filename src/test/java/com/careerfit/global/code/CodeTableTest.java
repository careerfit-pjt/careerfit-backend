package com.careerfit.global.code;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

/** resources/codes 의 실제 파일을 읽어서 확인 (스프링 없이) */
class CodeTableTest {

    private final CodeTable codeTable = new CodeTable(JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build());

    @Test
    void 다섯_종류_코드표를_모두_읽는다() {
        assertThat(codeTable.list(CodeType.JOB)).hasSize(2178);
        assertThat(codeTable.list(CodeType.REGION)).hasSize(297);
        assertThat(codeTable.list(CodeType.INDUSTRY)).hasSize(67);
        assertThat(codeTable.list(CodeType.JOB_TYPE)).hasSize(22);
        assertThat(codeTable.list(CodeType.EDUCATION)).hasSize(5);
    }

    @Test
    void 공고_데이터와_같은_사람인_코드다() {
        assertThat(codeTable.list(CodeType.JOB))
                .contains(new CodeItem("84", "백엔드/서버개발", null, "2", "IT개발·데이터"));
        assertThat(codeTable.list(CodeType.REGION))
                .contains(new CodeItem("101000", "서울", null, null, null))
                .contains(new CodeItem("101010", "서울 강남구", "101000", null, null));
        assertThat(codeTable.contains(CodeType.JOB_TYPE, "정규직")).isTrue();
        assertThat(codeTable.contains(CodeType.JOB_TYPE, "1")).isFalse();
    }

    @Test
    void 코드표에_없는_값만_보낸_순서대로_중복_없이_돌려준다() {
        List<String> unknown = codeTable.unknownCodes(CodeType.REGION,
                List.of("999999", "101000", "abc", "999999"));

        assertThat(unknown).containsExactly("999999", "abc");
    }

    @Test
    void 학력_코드표와_EducationLevel_순서가_같다() {
        assertThat(codeTable.list(CodeType.EDUCATION)).extracting(CodeItem::code)
                .containsExactlyElementsOf(Arrays.stream(EducationLevel.values()).map(EducationLevel::code).toList());
    }

    @Test
    void 코드를_이름으로_바꾸고_없는_코드는_뺀다() {
        assertThat(codeTable.names(CodeType.JOB, List.of("84", "없는코드", "87"))).containsExactly("백엔드/서버개발", "웹개발");
    }

    @Test
    void 구_군_코드의_시_도_코드를_중복_없이_돌려준다() {
        assertThat(codeTable.parentCodes(CodeType.REGION, List.of("101010", "101150", "102190", "106000", "없는코드")))
                .containsExactly("101000", "102000");
    }
}
