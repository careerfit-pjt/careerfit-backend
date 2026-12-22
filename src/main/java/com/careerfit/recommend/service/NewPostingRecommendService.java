package com.careerfit.recommend.service;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

import com.careerfit.recommend.dto.PositionScore;
import com.careerfit.recommend.dto.ScoringResult;
import com.careerfit.recommend.repository.NewPostingRecommendRepository;
import com.careerfit.recommend.repository.RecommendationSaveRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 새로 생긴 부문을 회원마다 채점해서(4-03) 추천 최저 점수 이상이면 저장한다 (5-05).
 * 저장한 줄(reason = new_posting)이 그대로 알림이 된다 (5-06).
 * 한 회원씩 채점하고 바로 저장해서, 한 회원이 실패해도 나머지는 계속된다. 언제 돌지는 NewPostingRecommendTrigger 가 정한다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NewPostingRecommendService {

    private final ScoringService scoringService;
    private final NewPostingRecommendRepository repository;
    private final RecommendationSaveRepository saveRepository;
    private final Clock clock;

    /**
     * @param targets 회원 번호 → 채점할 새 부문
     * @return 이번에 채점하지 못해 나중에 다시 할 것 (좌표가 아직 안 채워짐 · AI 서버 꺼짐 · 그사이 대표 이력서가 바뀜). 다 됐으면 비어 있다
     */
    public Map<Long, List<Long>> recommend(Map<Long, List<Long>> targets) {
        Set<Long> allIds = new HashSet<>();
        targets.values().forEach(allIds::addAll);
        Set<Long> recommendable = new HashSet<>(repository.findRecommendable(allIds, clock.instant()));

        Map<Long, List<Long>> remaining = new LinkedHashMap<>();
        int saved = 0;
        for (Map.Entry<Long, List<Long>> target : targets.entrySet()) {
            long userId = target.getKey();
            List<Long> positionIds = target.getValue().stream().filter(recommendable::contains).toList();
            if (positionIds.isEmpty()) {
                continue;
            }
            try {
                ScoringResult result = scoringService.scorePositions(userId, positionIds);
                Collection<Long> left = switch (result.status()) {
                    case SCORED -> {
                        OptionalInt count = saveRepository.saveNewPosting(userId, result.resumeId(),
                                result.scores().stream().filter(PositionScore::isRecommended).toList());
                        saved += count.orElse(0);
                        yield count.isPresent() ? result.pendingPositionIds() : positionIds;
                    }
                    case EMBEDDING_PENDING -> positionIds;
                    case NO_PROFILE -> List.of();   // 그사이 탈퇴한 회원
                };
                if (!left.isEmpty()) {
                    remaining.put(userId, List.copyOf(left));
                }
            } catch (RuntimeException e) {
                log.warn("새 공고 추천 실패, 다음에 다시: userId={}, {}", userId, e.getMessage());
                remaining.put(userId, positionIds);
            }
        }
        log.info("새 공고 추천: 회원 {}명, 새 부문 {}개 → 추천 {}줄, 다음에 다시 {}명",
                targets.size(), recommendable.size(), saved, remaining.size());
        return remaining;
    }
}
