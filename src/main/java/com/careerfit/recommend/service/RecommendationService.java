package com.careerfit.recommend.service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.global.response.PageResponse.PageInfo;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.recommend.dto.RecommendationPageResponse;
import com.careerfit.recommend.dto.RecommendationResponse;
import com.careerfit.recommend.repository.RecommendationQueryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 추천 목록 (5-02) */
@Service
@RequiredArgsConstructor
public class RecommendationService {

    public static final int MAX_SIZE = 50;

    private final UserRepository users;
    private final RecommendationQueryRepository recommendations;
    private final Clock clock;

    @Transactional(readOnly = true)
    public RecommendationPageResponse list(Long userId, int page, int size) {
        Map<String, Object> errors = new LinkedHashMap<>();
        if (page < 1) {
            errors.put("page", "page는 1 이상이어야 해요.");
        }
        if (size < 1 || size > MAX_SIZE) {
            errors.put("size", "size는 1~" + MAX_SIZE + " 사이여야 해요.");
        }
        if (!errors.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, errors);
        }
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → /me 와 같이 401
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Instant now = clock.instant();
        // 아주 큰 page 로 offset 이 int 를 넘지 않게 long 으로 계산
        long offset = (long) (page - 1) * size;
        List<RecommendationResponse> data = offset > Integer.MAX_VALUE
                ? List.of() : recommendations.findPage(userId, now, size, (int) offset);
        return new RecommendationPageResponse(data, recommendations.findBasis(userId).orElse(null),
                new PageInfo(page, size, recommendations.count(userId, now)));
    }
}
