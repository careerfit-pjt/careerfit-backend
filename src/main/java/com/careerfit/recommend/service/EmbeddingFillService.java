package com.careerfit.recommend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

import com.careerfit.global.aiclient.AiEmbeddingClient;
import com.careerfit.recommend.dto.EmbeddingScope;
import com.careerfit.recommend.dto.EmbeddingTarget;
import com.careerfit.recommend.repository.EmbeddingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 좌표가 빈 줄을 찾아 AI 서버로 계산해서 채운다 (4-02).
 * - 어떤 줄이 새로 생겼는지 전달받지 않고 "빈 줄"을 찾아 채운다. 그래서 중간에 실패해도 다음에 부르면 이어서 채워진다
 * - AI 서버 호출은 트랜잭션 밖에서 하고, 저장은 한 줄씩 한다
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmbeddingFillService {

    /** 한 번에 보내는 줄 수. AI 서버는 한 번에 한 요청만 계산하므로, 크게 잡으면 다른 요청이 그만큼 기다린다 */
    static final int BATCH_SIZE = 32;

    private final EmbeddingRepository repository;
    private final AiEmbeddingClient aiEmbeddingClient;

    /** 빈 줄을 전부 채운다. AI 서버가 꺼져 있으면 AI_FAILED 를 던지고, 그때까지 채운 줄은 남는다 */
    public void fill(EmbeddingScope scope) {
        switch (scope) {
            case POSTING -> {
                fill("부문", repository::findPositions, repository::savePosition);
                fill("요건", repository::findRequirements, repository::saveRequirement);
            }
            case RESUME -> {
                fill("이력서", repository::findResumes, repository::saveResume);
                fill("이력서 줄", repository::findResumeItems, repository::saveResumeItem);
            }
            case PROFILE -> fill("가입 폼", repository::findProfiles, repository::saveProfile);
        }
    }

    private <T extends EmbeddingTarget> void fill(String name, Finder<T> finder, BiPredicate<T, float[]> saver) {
        int filled = 0, skipped = 0;
        long afterId = 0;
        while (true) {
            List<T> targets = finder.find(afterId, BATCH_SIZE);
            if (targets.isEmpty()) {
                break;
            }
            afterId = targets.getLast().id();

            List<T> embeddable = targets.stream().filter(target -> !target.text().isBlank()).toList();
            List<float[]> embeddings = embeddable.isEmpty() ? List.of() : embed(name, embeddable);
            int saved = 0;
            for (int i = 0; i < embeddable.size(); i++) {
                if (embeddings.get(i) != null && saver.test(embeddable.get(i), embeddings.get(i))) {
                    saved++;
                }
            }
            filled += saved;
            skipped += targets.size() - saved;
        }
        if (filled + skipped > 0) {
            log.info("{} 좌표 채움: {}줄, 건너뜀 {}줄", name, filled, skipped);
        }
    }

    /** 한 줄이 잘못돼서 묶음 전체가 거절되면 한 줄씩 다시 보내, 잘못된 줄만 null 로 둔다 */
    private <T extends EmbeddingTarget> List<float[]> embed(String name, List<T> targets) {
        try {
            return aiEmbeddingClient.embed(targets.stream().map(EmbeddingTarget::text).toList());
        } catch (AiEmbeddingClient.RejectedException e) {
            List<float[]> embeddings = new ArrayList<>();
            for (T target : targets) {
                embeddings.add(embedOne(name, target));
            }
            return embeddings;
        }
    }

    private float[] embedOne(String name, EmbeddingTarget target) {
        try {
            return aiEmbeddingClient.embed(List.of(target.text())).getFirst();
        } catch (AiEmbeddingClient.RejectedException e) {
            log.warn("AI 서버가 받지 않는 글자라 좌표를 못 채움: {} id={}, {}", name, target.id(), e.getMessage());
            return null;
        }
    }

    @FunctionalInterface
    private interface Finder<T> {
        List<T> find(long afterId, int limit);
    }
}
