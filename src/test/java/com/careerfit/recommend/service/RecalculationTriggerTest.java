package com.careerfit.recommend.service;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.careerfit.recommend.dto.EmbeddingFilledEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.RecalculationNeededEvent;
import com.careerfit.recommend.repository.RecalculationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 언제 돌고 언제 다시 하는지 (5-01). DB 없이 확인 */
class RecalculationTriggerTest {

    static final int WAIT = 3_000;
    static final int QUIET = 200;
    static final Instant START = Instant.parse("2026-12-22T00:00:00Z");

    final RecalculationService service = mock(RecalculationService.class);
    final RecalculationRepository repository = mock(RecalculationRepository.class);
    final Clock clock = mock(Clock.class);
    RecalculationTrigger trigger = new RecalculationTrigger(service, repository, clock, true);

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(START);
        given(service.recalculate(anyLong())).willReturn(true);
    }

    @AfterEach
    void tearDown() {
        trigger.shutdown();
    }

    @Test
    void 요청이_오면_바로_계산하고_끝나면_다시_안_한다() {
        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));
        verify(service, timeout(WAIT)).recalculate(1L);

        filled(EmbeddingScope.PROFILE);
        verify(service, after(QUIET).times(1)).recalculate(1L);
    }

    @Test
    void 못_했으면_이력서나_가입_폼_좌표가_채워질_때_다시_한다() {
        given(service.recalculate(1L)).willReturn(false).willReturn(true);
        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));
        verify(service, timeout(WAIT)).recalculate(1L);

        filled(EmbeddingScope.POSTING);   // 공고 좌표는 회원 계산과 상관없음
        verify(service, after(QUIET).times(1)).recalculate(1L);

        filled(EmbeddingScope.RESUME);
        verify(service, timeout(WAIT).times(2)).recalculate(1L);
        filled(EmbeddingScope.PROFILE);
        verify(service, after(QUIET).times(2)).recalculate(1L);
    }

    @Test
    void 오류가_나도_남겨_두고_다시_한다() {
        given(service.recalculate(1L)).willThrow(new IllegalStateException("AI 서버 꺼짐")).willReturn(true);
        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));
        verify(service, timeout(WAIT)).recalculate(1L);

        filled(EmbeddingScope.PROFILE);
        verify(service, timeout(WAIT).times(2)).recalculate(1L);
    }

    @Test
    void 계산하는_사이_같은_회원_요청이_또_오면_한_번_더_한다() throws Exception {
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        given(service.recalculate(1L)).willAnswer(invocation -> {
            started.countDown();
            release.await(WAIT, TimeUnit.MILLISECONDS);
            return true;
        }).willReturn(true);
        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));
        started.await(WAIT, TimeUnit.MILLISECONDS);

        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));   // 계산 중에 폼을 또 고침
        release.countDown();
        verify(service, timeout(WAIT).times(2)).recalculate(1L);
    }

    @Test
    void 하루가_지나도_못_하면_포기한다() {
        given(service.recalculate(1L)).willReturn(false);
        trigger.onRecalculationNeeded(new RecalculationNeededEvent(1L));
        verify(service, timeout(WAIT)).recalculate(1L);

        given(clock.instant()).willReturn(START.plus(RecalculationTrigger.GIVE_UP_AFTER).plus(Duration.ofMinutes(5)));
        filled(EmbeddingScope.RESUME);
        verify(service, timeout(WAIT).times(2)).recalculate(1L);
        filled(EmbeddingScope.RESUME);
        verify(service, after(QUIET).times(2)).recalculate(1L);
    }

    @Test
    void 서버가_켜질_때_빠진_회원을_계산한다() {
        given(repository.findStaleUserIds()).willReturn(List.of(1L, 2L));
        trigger.onStartup();

        verify(service, timeout(WAIT)).recalculate(1L);
        verify(service, timeout(WAIT)).recalculate(2L);
    }

    @Test
    void 켜질_때_확인을_끄면_찾지_않는다() {
        trigger.shutdown();
        trigger = new RecalculationTrigger(service, repository, clock, false);
        trigger.onStartup();

        verify(repository, never()).findStaleUserIds();
        verify(service, after(QUIET).never()).recalculate(anyLong());
    }

    /** 앞 실행이 끝나 일꾼이 비면 다음 알림을 보낸다 */
    private void filled(EmbeddingScope scope) {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        trigger.onEmbeddingFilled(new EmbeddingFilledEvent(scope));
    }
}
