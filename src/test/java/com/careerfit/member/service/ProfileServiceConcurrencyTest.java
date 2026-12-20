package com.careerfit.member.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 같은 회원의 첫 저장이 동시에 와도 둘 다 성공하고 줄은 1개 (트랜잭션을 실제로 커밋해야 해서 @Transactional 없이 돌리고 끝나면 지운다).
 */
@SpringBootTest
class ProfileServiceConcurrencyTest {

    @Autowired
    ProfileService profileService;

    @Autowired
    UserRepository users;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private Long userId;

    @AfterEach
    void tearDown() {
        if (userId != null) {
            users.deleteById(userId);   // user_profiles 는 ON DELETE CASCADE
        }
    }

    @Test
    void 첫_저장이_동시에_와도_둘_다_성공하고_줄은_하나() throws Exception {
        userId = users.saveAndFlush(new User("profile-race@test.careerfit", "김지원", "hash")).getId();
        ProfileRequest request = new ProfileRequest(List.of("84"), null, List.of("101000"), null, null, null, null,
                List.of("Java"), null);

        CountDownLatch start = new CountDownLatch(1);
        Callable<Object> save = () -> {
            start.await();
            return profileService.save(userId, request);
        };
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Object> first = pool.submit(save);
            Future<Object> second = pool.submit(save);
            start.countDown();
            assertThat(first.get()).isNotNull();
            assertThat(second.get()).isNotNull();
        }

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Long.class, userId))
                .isEqualTo(1L);
    }
}
