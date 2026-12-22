package com.careerfit.posting.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.careerfit.posting.repository.PostingCleanupRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 오래된 마감 공고 정리 (S-04). 마감일이 keep-days 일보다 오래됐고 회원 데이터가 안 걸린 공고를 지운다.
 * 2-03 마감 처리는 status 만 바꾸고, 이미 closed 인 것을 여기서 지운다.
 * 한 번에 BATCH 개씩 짧은 트랜잭션으로 지워서 잠금을 오래 잡지 않는다.
 */
@Slf4j
@Service
public class PostingCleanupService {

    static final int BATCH = 100;

    private final PostingCleanupRepository cleanup;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final Duration keep;

    public PostingCleanupService(PostingCleanupRepository cleanup, TransactionTemplate tx, Clock clock,
                                 @Value("${careerfit.posting-cleanup.keep-days}") int keepDays) {
        if (keepDays < 1) {
            throw new IllegalArgumentException("careerfit.posting-cleanup.keep-days 는 1 이상이어야 해요: " + keepDays);
        }
        this.cleanup = cleanup;
        this.tx = tx;
        this.clock = clock;
        this.keep = Duration.ofDays(keepDays);
    }

    /** 지운 공고 수 */
    public int run() {
        Instant cutoff = clock.instant().minus(keep);
        int total = 0;
        while (true) {
            Integer deleted = tx.execute(status -> {
                List<Long> ids = cleanup.lockRemovable(cutoff, BATCH);
                return ids.isEmpty() ? null : cleanup.deleteIfStillRemovable(ids, cutoff);
            });
            if (deleted == null) {
                break;
            }
            total += deleted;
        }
        log.info("오래된 마감 공고 정리 끝: {}개 지움 (마감일 {} 이전)", total, cutoff);
        return total;
    }
}
