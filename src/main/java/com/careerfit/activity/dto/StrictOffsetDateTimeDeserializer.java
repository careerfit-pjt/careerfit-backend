package com.careerfit.activity.dto;

import java.time.DateTimeException;
import java.time.OffsetDateTime;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/**
 * 시간대가 붙은 날짜 글자("2026-12-24T14:00:00+09:00")만 받는다 (5-03).
 * 기본 Jackson 은 빈 글자 ""를 null 로, 숫자를 epoch 초로 바꿔 받아서, 빈 입력칸을 보내면 일정이 지워졌다.
 * JSON null 은 이 클래스를 거치지 않으므로 "null 이면 일정 지우기"는 그대로다.
 */
public final class StrictOffsetDateTimeDeserializer extends ValueDeserializer<OffsetDateTime> {

    @Override
    public OffsetDateTime deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_STRING) || parser.getString().isBlank()) {
            return context.reportInputMismatch(OffsetDateTime.class, "Expected an ISO-8601 date-time with offset");
        }
        try {
            return OffsetDateTime.parse(parser.getString());
        } catch (DateTimeException e) {
            return context.reportInputMismatch(OffsetDateTime.class, "Expected an ISO-8601 date-time with offset");
        }
    }
}
