package com.careerfit.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * 로그인 요청. 이메일 형식 · 비밀번호 길이는 여기서 따지지 않는다
 * (틀린 값은 어차피 일치하는 회원이 없으니 401 INVALID_CREDENTIALS).
 */
public record LoginRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String email,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotEmpty(message = "비밀번호를 입력해 주세요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String password
) {
    @Override
    public String toString() {
        return "LoginRequest"; // 로그에 비밀번호가 찍히지 않게
    }
}
