package com.careerfit.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record SignupRequest(
        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않아요.")
        @CodePointLength(max = 255, message = "이메일은 255자 이하여야 해요.")
        @JsonDeserialize(using = SignupRequest.StringDeserializer.class)
        String email,

        @NotBlank(message = "이름을 입력해 주세요.")
        @CodePointLength(max = 255, message = "이름은 255자 이하여야 해요.")
        @Pattern(regexp = "[^\\x00]*", message = "이름에 사용할 수 없는 문자가 있어요.")
        @JsonDeserialize(using = SignupRequest.StringDeserializer.class)
        String name,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotNull(message = "비밀번호를 입력해 주세요.")
        @CodePointLength(min = 8, message = "비밀번호는 8자 이상이어야 해요.")
        @JsonDeserialize(using = SignupRequest.StringDeserializer.class)
        String password
) {
    @Override
    public String toString() {
        return "SignupRequest";
    }

    static final class StringDeserializer extends ValueDeserializer<String> {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected a JSON string");
            }
            return parser.getString();
        }
    }
}
