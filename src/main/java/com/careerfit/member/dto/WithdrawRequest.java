package com.careerfit.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

/** DELETE /me 본문. 로그인된 채로 자리를 비운 사이 남이 탈퇴시키지 못하게 비밀번호를 다시 받는다 */
public record WithdrawRequest(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotNull(message = "비밀번호를 입력해 주세요")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String password
) {

    @Override
    public String toString() {
        return "WithdrawRequest";
    }
}
