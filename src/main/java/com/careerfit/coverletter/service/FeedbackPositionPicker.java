package com.careerfit.coverletter.service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.careerfit.coverletter.repository.FeedbackSourceRepository.PositionCandidate;
import org.springframework.stereotype.Component;

/**
 * 첨삭 기준 부문 고르기 (6-05). 부문을 고르는 규칙은 여기에만 둔다.
 * - 부문이 1개면 그것
 * - 여러 개면 지금은 요건이 가장 많은 부문 (같으면 번호가 작은 것)
 * 부문 좌표(positions.embedding, 4-02)가 채워지면 "자소서와 좌표가 가장 가까운 부문"으로 이 클래스만 바꾸면 된다
 */
@Component
public class FeedbackPositionPicker {

    private static final Comparator<PositionCandidate> MOST_REQUIREMENTS =
            Comparator.comparingInt(PositionCandidate::requirementCount).reversed()
                    .thenComparing(PositionCandidate::id);

    /** 고를 부문이 없으면 empty */
    public Optional<PositionCandidate> pick(List<PositionCandidate> candidates, String coverLetterContent) {
        return candidates.stream().min(MOST_REQUIREMENTS);
    }
}
