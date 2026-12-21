package com.careerfit.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.dto.ProfileResponse;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 다른 @Transactional 메서드(예: 2-04) 안에서 save 를 불러도, 첫 저장이 겹칠 때 바깥 트랜잭션이 깨지지 않는지.
 * 순서를 고정해서 겹침을 확실히 만든다:
 *   A: 바깥 트랜잭션 안에서 save → (커밋 전) B 에게 신호 → 잠깐 기다렸다가 커밋
 *   B: 신호를 받고 바깥 트랜잭션 안에서 save → A 가 만든 줄과 겹침 → A 커밋을 기다렸다가 수정으로 처리
 * 예전 방식(INSERT 실패 → 재시도)이었다면 B 의 바깥 트랜잭션이 rollback-only 가 돼서 실패한다.
 * 실제로 커밋해야 해서 @Transactional 없이 돌리고 끝나면 회원을 지운다.
 */
@SpringBootTest
class ProfileServiceOuterTransactionTest {

    @Autowired
    ProfileService profileService;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TransactionTemplate outer;

    private Long userId;

    @AfterEach
    void tearDown() {
        if (userId != null) {
            users.deleteById(userId);   // user_profiles 는 ON DELETE CASCADE
        }
    }

    @Test
    void 바깥_트랜잭션_안에서_첫_저장이_겹쳐도_둘_다_커밋되고_줄은_하나() throws Exception {
        userId = users.saveAndFlush(new User("profile-outer-tx@test.careerfit", "김지원", "hash")).getId();
        ProfileRequest requestA = request("84");
        ProfileRequest requestB = request("92");
        CountDownLatch aSaved = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<ProfileResponse> a = pool.submit(() -> outer.execute(status -> {
                ProfileResponse saved = profileService.save(userId, requestA);
                aSaved.countDown();
                sleep(300);   // B 가 A 의 커밋 전 줄과 겹치도록
                return saved;
            }));
            Future<ProfileResponse> b = pool.submit(() -> {
                aSaved.await();
                return outer.execute(status -> profileService.save(userId, requestB));
            });

            assertThat(a.get(30, TimeUnit.SECONDS).desiredRoles()).containsExactly("84");
            assertThat(b.get(30, TimeUnit.SECONDS).desiredRoles()).containsExactly("92");
        }

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Long.class, userId))
                .isEqualTo(1L);
        // 나중에 커밋된 B 의 값이 남고, 알림 설정은 DB 기본값 그대로
        assertThat(jdbcTemplate.queryForObject(
                "SELECT desired_roles[1] FROM user_profiles WHERE user_id = ?", String.class, userId)).isEqualTo("92");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT alert_min_score FROM user_profiles WHERE user_id = ?", Integer.class, userId)).isEqualTo(70);
    }

    private static ProfileRequest request(String role) {
        return new ProfileRequest(List.of(role), null, List.of("101000"), null, null, null, null, List.of("Java"), null);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
