package com.careerfit.recommend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.careerfit.recommend.dto.EmbeddingFilledEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.RecalculationNeededEvent;
import com.careerfit.recommend.repository.RecalculationRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 언제 회원 추천을 다시 계산할지 (5-01).
 * - 가입 폼 · 대표 이력서가 바뀌면(RecalculationNeededEvent) 커밋된 뒤 바로
 * - 회원 좌표가 아직 안 채워졌거나 AI 서버가 꺼져 있었으면 남겨 두고, 이력서 · 가입 폼 좌표 채우기가 끝날 때마다(4-02,
 *   5분마다도 돎) 다시 한다. 하루가 지나도 안 되면 포기
 * - 다시 계산할 회원은 메모리에만 들고 있어서, 서버가 켜질 때 DB 로 빠진 회원을 찾아 다시 줄 세운다
 */
@Slf4j
@Component
public class RecalculationTrigger {

    static final Duration GIVE_UP_AFTER = Duration.ofDays(1);

    private final RecalculationService recalculationService;
    private final RecalculationRepository repository;
    private final Clock clock;
    private final boolean startupCheck;

    /** 회원 번호 → 기다림. 계산하는 사이 같은 회원 요청이 또 오면 값이 바뀌어서 목록에서 빠지지 않는다 */
    private final Map<Long, Waiting> waiting = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor worker = newWorker();

    public RecalculationTrigger(RecalculationService recalculationService, RecalculationRepository repository,
                                Clock clock, @Value("${careerfit.recalculation.startup-check:true}") boolean startupCheck) {
        this.recalculationService = recalculationService;
        this.repository = repository;
        this.clock = clock;
        this.startupCheck = startupCheck;
    }

    /** 롤백되면 부르지 않는다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onRecalculationNeeded(RecalculationNeededEvent event) {
        request(List.of(event.userId()));
    }

    @EventListener
    public void onEmbeddingFilled(EmbeddingFilledEvent event) {
        if (event.scope() != EmbeddingScope.POSTING && !waiting.isEmpty()) {
            worker.execute(this::recalculateWaiting);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (!startupCheck) {
            return;
        }
        List<Long> stale = repository.findStaleUserIds();
        if (!stale.isEmpty()) {
            log.info("서버 시작: 추천을 다시 계산할 회원 {}명", stale.size());
            request(stale);
        }
    }

    private void request(Collection<Long> userIds) {
        Instant now = clock.instant();
        for (Long userId : userIds) {
            waiting.compute(userId, (id, old) -> new Waiting(now, old == null ? 0 : old.seq() + 1));
        }
        worker.execute(this::recalculateWaiting);
    }

    private void recalculateWaiting() {
        for (Map.Entry<Long, Waiting> entry : List.copyOf(waiting.entrySet())) {
            long userId = entry.getKey();
            Waiting started = entry.getValue();
            boolean done;
            try {
                done = recalculationService.recalculate(userId);
            } catch (RuntimeException e) {
                log.warn("회원 추천 다시 계산 실패, 다음에 다시: userId={}, {}", userId, e.getMessage());
                done = false;
            }
            if (done) {
                waiting.remove(userId, started);
            } else if (!started.since().plus(GIVE_UP_AFTER).isAfter(clock.instant()) && waiting.remove(userId, started)) {
                log.warn("하루가 지나도 다시 계산하지 못해 포기: userId={}", userId);
            }
        }
    }

    /** 스레드 1개. 기다리는 실행이 이미 있으면 버린다. 그 실행이 시작할 때 쌓인 회원을 전부 본다 */
    private static ThreadPoolExecutor newWorker() {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1),
                runnable -> new Thread(runnable, "recalculation"), new ThreadPoolExecutor.DiscardPolicy());
        worker.allowCoreThreadTimeOut(true);
        return worker;
    }

    @PreDestroy
    void shutdown() {
        worker.shutdownNow();
        if (!waiting.isEmpty()) {
            log.warn("추천을 다시 계산하지 못한 회원이 남은 채로 꺼짐 (서버를 켤 때 다시 찾음): {}", waiting.keySet());
        }
    }

    /**
     * @param since 마지막으로 요청한 시각. 포기 기준
     * @param seq   같은 회원 요청이 또 온 횟수
     */
    private record Waiting(Instant since, int seq) {
    }
}
