package com.careerfit.posting.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.aiclient.dto.RequirementSplitResult.PositionResult;
import com.careerfit.global.aiclient.dto.RequirementSplitResult.RequirementResult;
import com.careerfit.posting.dto.ParseTarget;
import com.careerfit.posting.repository.PostingParseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 서버 정리 결과를 공고 한 건 단위로 저장 (3-03).
 * 공고 하나가 한 트랜잭션이라, 저장 도중 실패하면 그 공고만 예전 상태로 남는다.
 */
@Service
@RequiredArgsConstructor
public class PostingParseSaveService {

    private final PostingParseRepository parseRepository;

    /**
     * parse_status 기록 → 부문 · 요건 upsert → 이번에 안 나온 것 숨기기.
     * 정리하는 사이 본문이 바뀌었으면 아무것도 안 하고 empty (pending 이라 다음에 새 본문으로 다시 정리됨)
     *
     * @return 이번에 처음 생긴 부문 번호. 숨겼다가 다시 나온 부문은 새 부문이 아니다
     */
    @Transactional
    public Optional<List<Long>> save(ParseTarget target, RequirementSplitResult result) {
        if (!parseRepository.updateParseStatus(target.id(), target.rawContent(), result.parseStatus())) {
            return Optional.empty();
        }

        List<Long> before = parseRepository.findPositionIds(target.id());
        Set<Long> keptPositionIds = new LinkedHashSet<>();
        for (PositionResult position : mergeSameName(result.positions())) {
            Long positionId = parseRepository.upsertPosition(
                    target.id(), position.name(), locationOrRegion(position.location(), target.region()));
            keptPositionIds.add(positionId);

            Set<Long> keptRequirementIds = new LinkedHashSet<>();
            for (RequirementResult requirement : position.requirements()) {
                keptRequirementIds.add(
                        parseRepository.upsertRequirement(positionId, requirement.type(), requirement.content()));
            }
            parseRepository.deactivateRequirementsExcept(positionId, keptRequirementIds);
        }
        parseRepository.deactivatePositionsExcept(target.id(), keptPositionIds);
        keptPositionIds.removeAll(before);
        return Optional.of(List.copyOf(keptPositionIds));
    }

    /**
     * 이름이 같은 부문이 두 번 오면 한 부문으로 합친다.
     * 안 합치면 두 번째 부문을 저장할 때 첫 번째 부문의 요건을 "안 나온 요건"으로 숨겨 버린다
     */
    private static List<PositionResult> mergeSameName(List<PositionResult> positions) {
        Map<String, List<RequirementResult>> byName = new LinkedHashMap<>();
        Map<String, String> locations = new LinkedHashMap<>();
        for (PositionResult p : positions) {
            byName.computeIfAbsent(p.name(), k -> new ArrayList<>())
                    .addAll(p.requirements() == null ? List.of() : p.requirements());
            locations.putIfAbsent(p.name(), p.location());
        }
        return byName.entrySet().stream()
                .map(e -> new PositionResult(e.getKey(), locations.get(e.getKey()), List.of(), e.getValue()))
                .toList();
    }

    /** 본문 표에 근무지가 없으면 공고 region (ERD positions.location) */
    private static String locationOrRegion(String location, String region) {
        return location == null || location.isBlank() ? region : location;
    }
}
