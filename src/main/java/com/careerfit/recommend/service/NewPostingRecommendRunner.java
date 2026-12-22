package com.careerfit.recommend.service;

import java.util.List;

import com.careerfit.recommend.dto.EmbeddingNeededEvent;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.NewPositionsEvent;
import com.careerfit.recommend.repository.NewPostingRecommendRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 서버를 켤 때 이 번호부터의 부문을 새 공고로 보고 추천을 다시 돌린다 (5-05).
 * 보통은 공고 정리 뒤 저절로 돌아서 필요 없고, 추천하기 전에 서버가 꺼졌거나 이 기능 전에 넣은 공고로 확인할 때 쓴다.
 * 이미 알림으로 저장된 추천은 그대로 둔다
 * <pre>
 * ./gradlew bootRun --args='--careerfit.new-posting.from-position-id=823'
 * </pre>
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "careerfit.new-posting.from-position-id")
@Order(3)
public class NewPostingRecommendRunner implements ApplicationRunner {

    private final NewPostingRecommendRepository repository;
    private final ApplicationEventPublisher events;

    @Value("${careerfit.new-posting.from-position-id}")
    private long fromPositionId;

    @Override
    public void run(ApplicationArguments args) {
        List<Long> positionIds = repository.findPositionIdsFrom(fromPositionId);
        if (!positionIds.isEmpty()) {
            events.publishEvent(new NewPositionsEvent(positionIds));
            events.publishEvent(new EmbeddingNeededEvent(EmbeddingScope.POSTING));
        }
    }
}
