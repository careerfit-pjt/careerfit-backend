package com.careerfit.notification.dto;

import java.time.OffsetDateTime;

/**
 * API 명세의 Notification 모양 (알림 센터 한 줄, 5-06).
 * 알림 표는 따로 없고 recommendations 한 줄 = 알림 한 개.
 * is_new: 마지막으로 확인한(모두 읽음) 뒤에 생긴 추천이면 true. 시각은 +09:00 으로 내보낸다.
 */
public record NotificationResponse(
        double score,
        boolean isNew,
        Ref position,
        PostingRef jobPosting,
        OffsetDateTime createdAt
) {

    /** 명세의 Ref 모양: {"id", "name"} */
    public record Ref(Long id, String name) {
    }

    /** 명세의 PostingRef 모양: 누르면 공고 상세로 가는 데 필요한 만큼 */
    public record PostingRef(Long id, String title, OffsetDateTime deadline, String status, Ref company) {
    }
}
