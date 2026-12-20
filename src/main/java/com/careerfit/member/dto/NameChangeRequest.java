package com.careerfit.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.databind.annotation.JsonDeserialize;

public record NameChangeRequest(
        @NotBlank(message = "이름을 입력해 주세요.")
        @CodePointLength(max = 255, message = "이름은 255자 이하여야 해요.")
        @Pattern(regexp = "[^\\x00]*", message = "이름에 사용할 수 없는 문자가 있어요.")
        @JsonDeserialize(using = StrictStringDeserializer.class)
        String name
) {
}
