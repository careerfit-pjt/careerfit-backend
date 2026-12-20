package com.careerfit.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

public record PasswordChangeRequest(
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotNull(message = "현재 비밀번호를 입력해 주세요")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    String currentPassword,

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @NotNull(message = "새로운 비밀번호를 입력해 주세요")
    @CodePointLength(min = 8, message = "비밀번호는 8자 이상이어야 합니다")
    @JsonDeserialize(using = StrictStringDeserializer.class)
    String newPassword
){

    @Override
    public String toString() {
        return "PasswordChangeRequest";
    }

}
