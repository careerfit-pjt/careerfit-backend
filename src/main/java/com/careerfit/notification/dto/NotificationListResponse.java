package com.careerfit.notification.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 알림 센터 목록 응답 (5-06). 명세대로 data 옆에 last_checked_at 을 같이 내보낸다.
 * {"data": [...], "last_checked_at": "2026-12-18T21:00:00+09:00"}
 */
public record NotificationListResponse(List<NotificationResponse> data, OffsetDateTime lastCheckedAt) {
}
