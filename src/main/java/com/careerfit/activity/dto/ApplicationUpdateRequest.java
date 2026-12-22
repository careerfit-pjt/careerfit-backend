package com.careerfit.activity.dto;

import java.time.OffsetDateTime;

import com.careerfit.member.dto.StrictStringDeserializer;
import jakarta.validation.constraints.Null;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * PATCH /applications/{id}. 보낸 칸만 바뀐다.
 * next_event_at 은 "안 보냄"(그대로)과 "null 로 보냄"(일정 지우기)이 달라서,
 * 둘을 구분하지 못하는 record 대신 setter 가 불렸는지를 기억하는 클래스로 만들었다.
 */
@Getter
public class ApplicationUpdateRequest {

    @Setter
    @Null(message = "공고는 바꿀 수 없어요. 다른 공고라면 새로 추가해 주세요.")
    private Long jobPostingId;

    @Setter(onMethod_ = @JsonDeserialize(using = StrictStringDeserializer.class))
    @Pattern(regexp = ApplicationCreateRequest.STAGES, message = ApplicationCreateRequest.STAGE_MESSAGE)
    private String stage;

    private OffsetDateTime nextEventAt;

    @Getter(lombok.AccessLevel.NONE)
    private boolean nextEventAtSent;

    /** JSON 에 next_event_at 이 있을 때만 불린다 (값이 null 이어도). 빈 글자 · 숫자는 400 */
    @JsonDeserialize(using = StrictOffsetDateTimeDeserializer.class)
    public void setNextEventAt(OffsetDateTime nextEventAt) {
        this.nextEventAt = nextEventAt;
        this.nextEventAtSent = true;
    }

    public boolean hasNextEventAt() {
        return nextEventAtSent;
    }
}
