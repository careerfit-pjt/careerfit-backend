package com.careerfit.global.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.Test;

class OwnerCheckTest {

    @Test
    void 내_데이터면_통과() {
        assertThatCode(() -> OwnerCheck.validate(1L, 1L))
                .doesNotThrowAnyException();
    }

    @Test
    void 남의_데이터면_403() {
        assertThatThrownBy(() -> OwnerCheck.validate(1L, 2L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void 오너_정보_없으면_403() {
        assertThatThrownBy(() -> OwnerCheck.validate(null, 1L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    void 번호가_128_이상이어도_값으로_비교() {
        assertThatCode(() -> OwnerCheck.validate(Long.valueOf(1000), Long.valueOf(1000)))
                .doesNotThrowAnyException();
    }
}
