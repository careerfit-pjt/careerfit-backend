package com.careerfit.recommend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.careerfit.recommend.dto.EmbeddingFilledEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.NewPositionsEvent;
import com.careerfit.recommend.repository.NewPostingRecommendRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 언제 새 공고를 추천할지 (5-05).
 * 공고 정리(3-03)가 새 부문을 알려 주면 적어 두었다가, 부문 · 요건 좌표가 다 채워지면(4-02) 그때 채점한다.
 * 채점하지 못한 회원은 남겨 두고, 좌표 채우기가 도는 5분마다 다시 한다.
 *
 * positions 표에는 생긴 시각이 없어서, 새 부문 번호는 정리할 때 알아내 메모리에만 들고 있다.
 * 추천하기 전에 프로그램이 꺼지면 잊어버리므로, 그때는 로그에 남긴 번호로 다시 돌린다 (NewPostingRecommendRunner)
 */
@Slf4j
@Component
public class NewPostingRecommendTrigger {

    /** 이만큼 지나도 채점하지 못한 회원은 포기한다. 하루가 지난 공고는 새 공고가 아니고, 계속 쌓이지도 않게 */
    static final Duration GIVE_UP_AFTER = Duration.ofDays(1);

    private final NewPostingRecommendService recommendService;
    private final NewPostingRecommendRepository repository;
    private final Clock clock;
    private final Queue<Batch> waiting = new ConcurrentLinkedQueue<>();
    private final ThreadPoolExecutor worker = newWorker();

    public NewPostingRecommendTrigger(NewPostingRecommendService recommendService,
                                      NewPostingRecommendRepository repository, Clock clock) {
        this.recommendService = recommendService;
        this.repository = repository;
        this.clock = clock;
    }

    /** 이때 이미 있던 회원만 대상이다. 뒤에 가입한 회원에게는 새 공고가 아니고, 가입할 때 전체를 계산한다 (5-01) */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNewPositions(NewPositionsEvent event) {
        long firstId = event.positionIds().stream().mapToLong(Long::longValue).min().orElseThrow();
        Map<Long, List<Long>> targets = new LinkedHashMap<>();
        for (Long userId : repository.findUserIds()) {
            targets.put(userId, event.positionIds());
        }
        log.info("새 부문 {}개(번호 {}부터), 좌표가 채워지면 회원 {}명에게 추천",
                event.positionIds().size(), firstId, targets.size());
        if (!targets.isEmpty()) {
            waiting.add(new Batch(firstId, clock.instant(), targets));
        }
    }

    /** 채우기가 AI 서버 때문에 멈췄으면 이 알림이 안 와서, 다음에 다 채워질 때까지 기다린다 */
    @EventListener
    public void onEmbeddingFilled(EmbeddingFilledEvent event) {
        if (event.scope() == EmbeddingScope.POSTING && !waiting.isEmpty()) {
            worker.execute(this::recommendWaiting);
        }
    }

    /** 끝난 것만 목록에서 빼서, 도는 중에 프로그램이 꺼져도 shutdown 이 남은 번호를 로그에 남긴다 */
    private void recommendWaiting() {
        for (Batch batch : List.copyOf(waiting)) {
            Map<Long, List<Long>> remaining = batch.targets();
            try {
                remaining = recommendService.recommend(batch.targets());
            } catch (RuntimeException e) {
                log.warn("새 공고 추천 멈춤, 다음에 다시: {}", e.getMessage());
            }
            if (!remaining.isEmpty()) {
                if (batch.createdAt().plus(GIVE_UP_AFTER).isAfter(clock.instant())) {
                    waiting.add(new Batch(batch.firstId(), batch.createdAt(), remaining));
                } else {
                    log.warn("하루가 지나도 채점하지 못해 포기: 부문 번호 {}부터, 회원 {}", batch.firstId(), remaining.keySet());
                }
            }
            waiting.remove(batch);
        }
    }

    /** 스레드 1개. 기다리는 실행이 이미 있으면 버린다. 그 실행이 시작할 때 쌓인 것을 전부 본다 */
    private static ThreadPoolExecutor newWorker() {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1),
                runnable -> new Thread(runnable, "new-posting-recommend"), new ThreadPoolExecutor.DiscardPolicy());
        worker.allowCoreThreadTimeOut(true);
        return worker;
    }

    @PreDestroy
    void shutdown() {
        worker.shutdownNow();
        for (Batch batch : waiting) {
            log.warn("추천하지 못한 새 부문이 남은 채로 꺼짐. 서버를 켤 때 --careerfit.new-posting.from-position-id={} 로 다시",
                    batch.firstId());
        }
    }

    /**
     * 정리 한 번에서 나온 새 부문들
     *
     * @param firstId 가장 작은 부문 번호. 다시 돌릴 때 쓴다
     * @param targets 회원 번호 → 아직 채점하지 못한 부문
     */
    private record Batch(long firstId, Instant createdAt, Map<Long, List<Long>> targets) {
    }
}
