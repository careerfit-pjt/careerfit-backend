package com.careerfit.recommend.service;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.careerfit.global.aiclient.AiEmbeddingClient;
import com.careerfit.recommend.dto.PositionScore;
import com.careerfit.recommend.dto.ScoringResult;
import com.careerfit.recommend.dto.ScoringResult.Status;
import com.careerfit.recommend.dto.ScoringTarget;
import com.careerfit.recommend.repository.ScoringRepository;
import com.careerfit.recommend.repository.ScoringRepository.Candidate;
import com.careerfit.recommend.repository.ScoringRepository.RequirementMatch;
import com.careerfit.recommend.service.MatchScore.RequirementSimilarity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 회원 ↔ 부문 예상 적합도 계산 (4-03). LLM 없이 저장된 좌표로 계산하고, 저장은 부르는 쪽(5-01 · 5-05)이 한다.
 * ① 조건 거르기(지역 · 직무 · 고용 형태 · 경력 · 학력 · 진행 중) → ② 좌표가 가까운 부문 → ③ 요건 점수 → 합치기 (MatchScore)
 *
 * 점수는 다른 부문과 비교하지 않고 그 부문만 보고 정해서, 같은 회원 · 같은 부문이면 어느 함수로 불러도 같다.
 * 대표 이력서가 없으면 태그 좌표를 AI 서버에 물어본다. 꺼져 있으면 AI_FAILED 를 던지고,
 * 응답을 기다리는 동안 DB 연결을 잡지 않게 트랜잭션 밖에서 부르는 게 좋다
 */
@Service
@RequiredArgsConstructor
public class ScoringService {

    /**
     * 한 회원에게 채점하는 최대 부문 수. 공고가 많아져도 계산이 계속 늘지 않게 가까운 것부터 자른다.
     * 2026-12-22 데이터(부문 822개)에서는 조건을 통과한 부문이 가장 많은 회원도 200개라 잘린 부문이 없었다
     */
    static final int MAX_CANDIDATES = 200;

    private final ScoringRepository repository;
    private final AiEmbeddingClient aiEmbeddingClient;

    /** 회원 한 명 × 전체 공고 (5-01 회원 다시 계산). 가까운 부문 200개까지 */
    public ScoringResult scoreAll(long userId) {
        return score(userId, null);
    }

    /** 회원 한 명 × 정해진 부문 (5-05 새 공고 추천 배치). 조건에 안 맞는 부문은 결과에서 빠진다 */
    public ScoringResult scorePositions(long userId, Collection<Long> positionIds) {
        return score(userId, positionIds);
    }

    /** @param positionIds null 이면 전체 */
    private ScoringResult score(long userId, Collection<Long> positionIds) {
        Optional<ScoringTarget> found = repository.findTarget(userId);
        if (found.isEmpty()) {
            return ScoringResult.notScored(Status.NO_PROFILE);
        }
        ScoringTarget target = found.get();
        if (target.embedding() == null) {
            return ScoringResult.notScored(Status.EMBEDDING_PENDING);
        }

        // 채점 못 한 부문을 먼저 찾는다. 그사이 좌표가 채워진 부문은 양쪽에 다 나올 뿐 빠지지 않는다
        List<Long> pending = repository.findPending(target, positionIds);
        List<Candidate> candidates = positionIds == null
                ? repository.findNearest(target, MAX_CANDIDATES)
                : repository.findAmong(target, positionIds);
        Map<Long, List<RequirementSimilarity>> requirements = matchRequirements(target, candidates);

        MatchScore matchScore = target.resumeId() != null ? MatchScore.RESUME : MatchScore.PROFILE;
        List<PositionScore> scores = candidates.stream()
                .map(c -> new PositionScore(c.positionId(),
                        matchScore.of(c.similarity(), requirements.getOrDefault(c.positionId(), List.of()))))
                .sorted(Comparator.comparing(PositionScore::score).reversed()
                        .thenComparing(PositionScore::positionId))
                .toList();
        return new ScoringResult(Status.SCORED, target.resumeId(), scores, pending);
    }

    /** 부문 번호 → 요건별 유사도. 요건이 없는 부문은 들어 있지 않다 */
    private Map<Long, List<RequirementSimilarity>> matchRequirements(ScoringTarget target, List<Candidate> candidates) {
        List<Long> ids = candidates.stream().map(Candidate::positionId).toList();
        List<RequirementMatch> matches;
        if (target.resumeId() != null) {
            matches = repository.matchResumeItems(ids, target.resumeId());
        } else if (!target.tags().isEmpty() && repository.hasRequirements(ids)) {
            matches = repository.matchTags(ids, aiEmbeddingClient.embed(target.tags()));
        } else {
            matches = List.of();
        }
        return matches.stream().collect(Collectors.groupingBy(RequirementMatch::positionId, Collectors.mapping(
                m -> new RequirementSimilarity(m.type(), m.similarity()), Collectors.toList())));
    }
}
