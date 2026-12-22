package com.careerfit.recommend.dto;

import java.util.List;

/** "공고를 정리해서 부문이 새로 생겼다"는 알림 (5-05). 좌표가 채워지면 회원들에게 추천한다 */
public record NewPositionsEvent(
        List<Long> positionIds
) {
}
