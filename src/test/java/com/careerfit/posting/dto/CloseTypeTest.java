package com.careerfit.posting.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CloseTypeTest {

    @Test
    void 저장된_이름을_명세_코드로_바꾼다() {
        assertThat(CloseType.toCode("마감일")).isEqualTo("1");
        assertThat(CloseType.toCode("접수 마감일")).isEqualTo("1");
        assertThat(CloseType.toCode("채용시")).isEqualTo("2");
        assertThat(CloseType.toCode("상시채용")).isEqualTo("3");
        assertThat(CloseType.toCode("수시")).isEqualTo("4");
    }

    @Test
    void 이미_코드면_그대로() {
        assertThat(CloseType.toCode("1")).isEqualTo("1");
        assertThat(CloseType.toCode("4")).isEqualTo("4");
    }

    @Test
    void 비었거나_모르는_값은_null() {
        assertThat(CloseType.toCode(null)).isNull();
        assertThat(CloseType.toCode(" ")).isNull();
        assertThat(CloseType.toCode("5")).isNull();
        assertThat(CloseType.toCode("곧마감")).isNull();
    }
}
