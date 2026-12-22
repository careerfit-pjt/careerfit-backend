package com.careerfit.recommend.service;

import java.util.Set;

import com.careerfit.recommend.dto.PositionScore;
import com.careerfit.recommend.dto.ScoringResult;
import com.careerfit.recommend.repository.RecalculationRepository;
import com.careerfit.recommend.repository.RecommendationSaveRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 회원 한 명 × 전체 공고를 다시 채점해서(4-03) 추천 줄을 새로 맞춘다 (5-01).
 * 다시 계산한 줄(recalculated)은 알림이 아니다 (5-06). 언제 돌지는 RecalculationTrigger 가 정한다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecalculationService {

    private final ScoringService scoringService;
    private final RecalculationRepository repository;
    private final RecommendationSaveRepository saveRepository;

    /**
     * 채점은 AI 서버를 부를 수 있어서 트랜잭션 밖에서 하고, 저장만 한 트랜잭션으로 한다.
     * 채점을 끝까지 못 했으면(좌표가 아직 없음 · 그사이 대표 이력서가 바뀜) 저장해 둔 추천을 건드리지 않는다.
     * AI 서버가 꺼져 있으면 AI_FAILED 를 그대로 던진다
     *
     * @return 끝났으면 true (가입 폼이 없는 회원도 할 일이 없으니 true). 나중에 다시 해야 하면 false
     */
    public boolean recalculate(long userId) {
        Set<Long> before = repository.findPositionIds(userId);
        ScoringResult result = scoringService.scoreAll(userId);
        return switch (result.status()) {
            case NO_PROFILE -> true;
            case EMBEDDING_PENDING -> false;
            case SCORED -> {
                var recommended = result.scores().stream().filter(PositionScore::isRecommended).toList();
                boolean saved = saveRepository.saveRecalculated(userId, result.resumeId(), recommended,
                        result.pendingPositionIds(), before);
                if (saved) {
                    log.info("회원 추천 다시 계산: userId={}, 추천 {}줄, 좌표가 덜 채워진 부문 {}개",
                            userId, recommended.size(), result.pendingPositionIds().size());
                }
                yield saved;
            }
        };
    }
}
