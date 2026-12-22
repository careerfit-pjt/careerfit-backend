package com.careerfit.recommend.service;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.careerfit.recommend.dto.EmbeddingFilledEvent;
import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 언제 좌표를 채울지 (4-02).
 * - 줄을 저장한 쪽이 EmbeddingNeededEvent 를 보내면 커밋된 뒤 바로
 * - 그때 AI 서버가 꺼져 있었거나 서버가 꺼졌으면, 정해진 시각마다 빈 줄을 다시 찾아서
 */
@Slf4j
@Component
public class EmbeddingFillTrigger {

    private final EmbeddingFillService fillService;
    private final ApplicationEventPublisher events;
    private final Map<EmbeddingScope, ThreadPoolExecutor> workers = new EnumMap<>(EmbeddingScope.class);

    public EmbeddingFillTrigger(EmbeddingFillService fillService, ApplicationEventPublisher events) {
        this.fillService = fillService;
        this.events = events;
        for (EmbeddingScope scope : EmbeddingScope.values()) {
            workers.put(scope, newWorker(scope));
        }
    }

    /** 롤백되면 부르지 않는다. 트랜잭션 없이 보낸 알림(공고 정리 끝)은 바로 받는다 */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmbeddingNeeded(EmbeddingNeededEvent event) {
        request(event.scope());
    }

    @Scheduled(cron = "${careerfit.embedding.cron}", zone = "Asia/Seoul")
    public void fillAll() {
        for (EmbeddingScope scope : EmbeddingScope.values()) {
            request(scope);
        }
    }

    /**
     * 단위마다 스레드 1개라 같은 줄을 두 번 계산하지 않는다.
     * 기다리는 요청이 이미 하나 있으면 버린다. 그 요청이 시작할 때 빈 줄을 새로 찾으므로 빠지는 줄이 없다
     */
    private void request(EmbeddingScope scope) {
        workers.get(scope).execute(() -> {
            try {
                fillService.fill(scope);
                events.publishEvent(new EmbeddingFilledEvent(scope));
            } catch (RuntimeException e) {
                log.warn("좌표 채우기 멈춤, 다음에 이어서: {}, {}", scope, e.getMessage());
            }
        });
    }

    /** 할 일이 없으면 스레드가 사라진다. 데이터 가져오기(import-data)는 다 채운 뒤 프로그램이 꺼진다 */
    private static ThreadPoolExecutor newWorker(EmbeddingScope scope) {
        ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(1),
                runnable -> new Thread(runnable, "embedding-" + scope.name().toLowerCase()),
                new ThreadPoolExecutor.DiscardPolicy());
        worker.allowCoreThreadTimeOut(true);
        return worker;
    }

    @PreDestroy
    void shutdown() {
        workers.values().forEach(ThreadPoolExecutor::shutdownNow);
    }
}
