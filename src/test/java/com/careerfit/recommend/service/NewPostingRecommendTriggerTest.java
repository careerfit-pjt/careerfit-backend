package com.careerfit.recommend.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.careerfit.recommend.dto.EmbeddingFilledEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.NewPositionsEvent;
import com.careerfit.recommend.repository.NewPostingRecommendRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 언제 돌고 언제 다시 하는지 (5-05). DB 없이 확인 */
class NewPostingRecommendTriggerTest {

    static final int WAIT = 3_000;
    static final int QUIET = 200;
    static final Instant START = Instant.parse("2026-12-22T00:00:00Z");
    static final Map<Long, List<Long>> ALL = Map.of(1L, List.of(10L, 11L), 2L, List.of(10L, 11L));

    final NewPostingRecommendService service = mock(NewPostingRecommendService.class);
    final NewPostingRecommendRepository repository = mock(NewPostingRecommendRepository.class);
    final Clock clock = mock(Clock.class);
    final NewPostingRecommendTrigger trigger = new NewPostingRecommendTrigger(service, repository, clock);

    @BeforeEach
    void setUp() {
        given(clock.instant()).willReturn(START);
        given(repository.findUserIds()).willReturn(List.of(1L, 2L));
        given(service.recommend(any())).willReturn(Map.of());
    }

    @AfterEach
    void tearDown() {
        trigger.shutdown();
    }

    @Test
    void 부문_좌표가_다_채워진_뒤에_그때_있던_회원_모두에게_돌린다() {
        trigger.onNewPositions(new NewPositionsEvent(List.of(10L, 11L)));
        given(repository.findUserIds()).willReturn(List.of(1L, 2L, 3L));   // 뒤에 가입한 3번은 대상이 아니다
        trigger.onEmbeddingFilled(new EmbeddingFilledEvent(EmbeddingScope.RESUME));
        verify(service, after(QUIET).never()).recommend(any());

        filled();
        verify(service, timeout(WAIT)).recommend(ALL);
    }

    @Test
    void 새_부문이_없거나_이미_끝났으면_돌지_않는다() {
        filled();
        verify(service, after(QUIET).never()).recommend(any());

        trigger.onNewPositions(new NewPositionsEvent(List.of(10L, 11L)));
        filled();
        verify(service, timeout(WAIT)).recommend(ALL);
        settle();
        filled();
        verify(service, after(QUIET).times(1)).recommend(any());
    }

    @Test
    void 채점하지_못한_회원만_다음에_다시_한다() {
        Map<Long, List<Long>> left = Map.of(2L, List.of(11L));
        given(service.recommend(ALL)).willReturn(left);

        trigger.onNewPositions(new NewPositionsEvent(List.of(10L, 11L)));
        filled();
        verify(service, timeout(WAIT)).recommend(ALL);
        settle();
        filled();
        verify(service, timeout(WAIT)).recommend(left);
    }

    @Test
    void 도중에_오류가_나도_통째로_다시_한다() {
        given(service.recommend(ALL)).willThrow(new IllegalStateException("DB 끊김")).willReturn(Map.of());

        trigger.onNewPositions(new NewPositionsEvent(List.of(10L, 11L)));
        filled();
        verify(service, timeout(WAIT)).recommend(ALL);
        settle();
        filled();
        verify(service, timeout(WAIT).times(2)).recommend(ALL);
    }

    @Test
    void 하루가_지나도_채점하지_못한_회원은_포기한다() {
        given(service.recommend(ALL)).willReturn(ALL);
        trigger.onNewPositions(new NewPositionsEvent(List.of(10L, 11L)));
        given(clock.instant()).willReturn(START.plus(Duration.ofDays(1)));

        filled();
        verify(service, timeout(WAIT)).recommend(ALL);
        settle();
        filled();
        verify(service, after(QUIET).times(1)).recommend(any());
    }

    @Test
    void 회원이_없으면_돌지_않는다() {
        given(repository.findUserIds()).willReturn(List.of());

        trigger.onNewPositions(new NewPositionsEvent(List.of(10L)));
        filled();

        verify(service, after(QUIET).never()).recommend(any());
    }

    private void filled() {
        trigger.onEmbeddingFilled(new EmbeddingFilledEvent(EmbeddingScope.POSTING));
    }

    /** recommend 가 불린 뒤 결과를 목록에 반영할 때까지 잠깐 기다린다 */
    private static void settle() {
        try {
            Thread.sleep(QUIET);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
