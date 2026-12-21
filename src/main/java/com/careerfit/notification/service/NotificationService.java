package com.careerfit.notification.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.notification.dto.NotificationCountResponse;
import com.careerfit.notification.dto.NotificationListResponse;
import com.careerfit.notification.repository.NotificationQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림 센터 (5-06): 🔔 숫자 · 목록 · 모두 읽음.
 * 토큰은 맞는데 회원이 없으면(탈퇴 등) 다른 회원 API 처럼 401 → 다시 로그인.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    /** 목록에 보여 줄 최대 개수. 명세에 페이지가 없어서 최근 것만 자른다 */
    static final int LIST_LIMIT = 50;

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final NotificationQueryRepository notifications;

    @Transactional(readOnly = true)
    public NotificationCountResponse count(Long userId) {
        return notifications.countUnread(userId)
                .map(NotificationCountResponse::new)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    /** 목록을 열기만 해서는 읽음 처리하지 않는다 (모두 읽음 버튼으로만) */
    @Transactional(readOnly = true)
    public NotificationListResponse list(Long userId) {
        OffsetDateTime lastCheckedAt = notifications.findLastCheckedAt(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        return new NotificationListResponse(
                notifications.findRecent(userId, lastCheckedAt, LIST_LIMIT),
                lastCheckedAt.atZoneSameInstant(SEOUL).toOffsetDateTime());
    }

    @Transactional
    public void readAll(Long userId) {
        if (notifications.markAllRead(userId) == 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
    }
}
