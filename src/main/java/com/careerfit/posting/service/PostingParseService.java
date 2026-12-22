package com.careerfit.posting.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.careerfit.global.aiclient.AiPostingClient;
import com.careerfit.global.aiclient.dto.RequirementSplitResult;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.posting.dto.ParseMode;
import com.careerfit.posting.dto.ParseSummary;
import com.careerfit.posting.dto.ParseTarget;
import com.careerfit.posting.repository.PostingParseRepository;
import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.NewPositionsEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * 공고 다시 정리 (3-03): AI 서버로 부문 · 요건을 나누고(3-01 · 3-02) 결과를 DB 에 저장한다.
 * - AI 서버 호출은 트랜잭션 밖에서 한다 (응답 기다리는 동안 DB 연결을 잡지 않으려고)
 * - 정리가 끝나면 새로 생긴 부문 · 요건의 좌표를 채우라고 알리고(4-02), 새 부문을 회원에게 추천하라고 알린다 (5-05)
 * - 한 공고가 실패해도 나머지는 계속 정리하고, 실패한 공고는 pending 그대로 둬서 다음에 다시 한다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostingParseService {

    private final PostingParseRepository parseRepository;
    private final PostingParseSaveService saveService;
    private final AiPostingClient aiPostingClient;
    private final ApplicationEventPublisher events;

    /** 여러 공고 정리. 데이터 적재(import-data) 뒤 PostingParseRunner 로 부른다 */
    public ParseSummary parse(ParseMode mode) {
        List<ParseTarget> targets = parseRepository.findTargets(mode);
        log.info("공고 다시 정리 시작: mode={}, 대상 {}건", mode, targets.size());

        List<Long> newPositionIds = new ArrayList<>();
        int ruleOk = 0, failed = 0, skipped = 0, errors = 0;
        for (ParseTarget target : targets) {
            try {
                String status = parseOne(target, newPositionIds);
                if (status == null) {
                    skipped++;
                } else if ("failed".equals(status)) {
                    failed++;
                } else {
                    ruleOk++;
                }
            } catch (RuntimeException e) {
                errors++;
                log.warn("공고 정리 실패, 다음에 다시: postingId={}, {}", target.id(), e.getMessage());
            }
        }

        ParseSummary summary = new ParseSummary(ruleOk, failed, skipped, errors);
        log.info("공고 다시 정리 끝: {}", summary);
        publishParsed(newPositionIds);
        return summary;
    }

    /** 공고 한 건 정리 (본문을 고친 뒤 바로 다시 정리할 때). 저장한 parse_status, 본문이 그사이 바뀌었으면 null */
    public String reparse(Long postingId) {
        ParseTarget target = parseRepository.findTarget(postingId)
                .orElseThrow(() -> new BusinessException(ErrorCode.JOB_POSTING_NOT_FOUND));
        List<Long> newPositionIds = new ArrayList<>();
        String status = parseOne(target, newPositionIds);
        publishParsed(newPositionIds);
        return status;
    }

    /** 새 부문을 먼저 알려야, 좌표가 채워졌을 때 추천할 부문이 빠지지 않는다 */
    private void publishParsed(List<Long> newPositionIds) {
        if (!newPositionIds.isEmpty()) {
            events.publishEvent(new NewPositionsEvent(List.copyOf(newPositionIds)));
        }
        events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.POSTING));
    }

    /**
     * 처음 생긴 부문은 newPositionIds 에 담는다. 정리 규칙만 바꿔서 다시 돌린 공고(pending 아님)는 담지 않는다.
     * 규칙이 바뀌어 부문 이름이 달라진 것뿐이라, 예전 공고가 "새 공고"로 알림이 가면 안 된다
     */
    private String parseOne(ParseTarget target, List<Long> newPositionIds) {
        RequirementSplitResult result = aiPostingClient.splitRequirements(target.title(), target.rawContent());
        Optional<List<Long>> created = saveService.save(target, result);
        if (created.isEmpty()) {
            log.info("정리하는 사이 본문이 바뀌어 저장 안 함: postingId={}", target.id());
            return null;
        }
        if (target.pending()) {
            newPositionIds.addAll(created.get());
        }
        return result.parseStatus();
    }
}
