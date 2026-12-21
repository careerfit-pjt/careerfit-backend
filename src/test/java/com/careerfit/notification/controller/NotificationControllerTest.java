package com.careerfit.notification.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.member.service.ProfileService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB 로 알림 센터 확인 (5-06).
 * 추천(recommendations) 줄은 5-05 배치가 아직 없어서 테스트 안에서 지어낸 줄을 직접 넣는다.
 * 기업 · 공고 · 부문도 모두 지어낸 값 (NOTI- 로 시작). 끝나면 @Transactional 이 전부 되돌린다.
 *
 * 시각은 DB 의 now() 를 기준으로 상대값으로 넣는다.
 * 테스트 하나가 트랜잭션 하나라 그 안에서 now() 는 늘 같은 값 (모두 읽음도 now() 로 찍힘).
 * - 마지막 확인: now() - 1일
 * - 확인 전 추천: now() - 2일 / 확인 뒤 추천: now() - 1시간
 * - 모두 읽음 뒤에 들어온 추천: now() + 1초
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationControllerTest {

    private static final String BEFORE_CHECK = "now() - interval '2 days'";
    private static final String AFTER_CHECK = "now() - interval '1 hour'";
    private static final String AFTER_READ_ALL = "now() + interval '1 second'";

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    UserRepository users;

    @Autowired
    ProfileService profileService;

    @Autowired
    EntityManager em;

    @Autowired
    JdbcTemplate jdbc;

    Long me;
    Long other;
    Long companyId;
    Long postingId;

    @BeforeEach
    void setUp() {
        me = users.saveAndFlush(new User("noti-me@test.careerfit", "김지원", "hash")).getId();
        other = users.saveAndFlush(new User("noti-other@test.careerfit", "박서준", "hash")).getId();
        profileService.save(me, form());   // 가입 폼 끝냄. 알림은 DB 기본값 (켜짐, 70점)
        profileService.save(other, form());
        em.flush();
        em.clear();
        jdbc.update("UPDATE users SET last_checked_at = now() - interval '1 day' WHERE id IN (?, ?)", me, other);

        companyId = jdbc.queryForObject("""
                INSERT INTO companies (saramin_company_id, name) VALUES ('NOTI-C1', '(주)알림테스트') RETURNING id
                """, Long.class);
        postingId = posting("NOTI-1", "[알림테스트] 백엔드 개발자 채용", "open", "'2027-01-31T14:59:59Z'");
    }

    // 🔔 숫자

    @Test
    void 조건에_맞는_새_추천만_센다() throws Exception {
        recommend(me, position("백엔드"), "86.5", "new_posting", AFTER_CHECK);           // ✔
        recommend(me, position("서버"), "70", "new_posting", AFTER_CHECK);               // ✔ 기준 점수와 같음
        recommend(me, position("데이터"), "69.99", "new_posting", AFTER_CHECK);          // 기준 미만
        recommend(me, position("프론트"), "95", "recalculated", AFTER_CHECK);            // 다시 계산은 알림 아님
        recommend(me, position("인프라"), "90", "new_posting", BEFORE_CHECK);            // 이미 확인함
        recommend(other, position("모바일"), "99", "new_posting", AFTER_CHECK);          // 남의 추천

        count(me).andExpect(status().isOk()).andExpect(jsonPath("$.data.unread").value(2));
        count(other).andExpect(jsonPath("$.data.unread").value(1));
    }

    @Test
    void 숨긴_부문은_알림에_안_나온다() throws Exception {
        Long hidden = position("백엔드");
        recommend(me, hidden, "90", "new_posting", AFTER_CHECK);
        jdbc.update("UPDATE positions SET is_active = false WHERE id = ?", hidden);

        count(me).andExpect(jsonPath("$.data.unread").value(0));
        list(me).andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void 추천이_없으면_0() throws Exception {
        count(me).andExpect(status().isOk()).andExpect(jsonPath("$.data.unread").value(0));
    }

    @Test
    void 마지막_확인과_같은_시각에_생긴_추천은_이미_확인한_것() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", "(SELECT last_checked_at FROM users WHERE id = " + me + ")");

        count(me).andExpect(jsonPath("$.data.unread").value(0));
    }

    @Test
    void 기준_점수를_바꾸면_바로_반영된다() throws Exception {
        recommend(me, position("백엔드"), "75", "new_posting", AFTER_CHECK);
        recommend(me, position("서버"), "85", "new_posting", AFTER_CHECK);
        count(me).andExpect(jsonPath("$.data.unread").value(2));

        changeAlert(me, "{\"alert_min_score\":80}");
        count(me).andExpect(jsonPath("$.data.unread").value(1));

        changeAlert(me, "{\"alert_min_score\":90}");
        count(me).andExpect(jsonPath("$.data.unread").value(0));

        changeAlert(me, "{\"alert_min_score\":50}");
        count(me).andExpect(jsonPath("$.data.unread").value(2));
    }

    @Test
    void 알림을_끄면_0이고_다시_켜면_돌아온다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);

        changeAlert(me, "{\"alert_enabled\":false}");
        count(me).andExpect(jsonPath("$.data.unread").value(0));
        list(me).andExpect(jsonPath("$.data.length()").value(0));

        changeAlert(me, "{\"alert_enabled\":true}");
        count(me).andExpect(jsonPath("$.data.unread").value(1));
        list(me).andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void 가입_폼을_안_끝낸_회원은_0이고_목록도_비어_있다() throws Exception {
        Long noProfile = users.saveAndFlush(new User("noti-no-profile@test.careerfit", "이하늘", "hash")).getId();
        jdbc.update("UPDATE users SET last_checked_at = now() - interval '1 day' WHERE id = ?", noProfile);
        recommend(noProfile, position("백엔드"), "90", "new_posting", AFTER_CHECK);

        count(noProfile).andExpect(status().isOk()).andExpect(jsonPath("$.data.unread").value(0));
        list(noProfile).andExpect(status().isOk()).andExpect(jsonPath("$.data.length()").value(0));
    }

    // 모두 읽음

    @Test
    void 모두_읽음을_누르면_0() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);
        recommend(me, position("서버"), "80", "new_posting", AFTER_CHECK);
        count(me).andExpect(jsonPath("$.data.unread").value(2));

        readAll(me).andExpect(status().isNoContent()).andExpect(content().string(""));

        count(me).andExpect(jsonPath("$.data.unread").value(0));
        assertThat(lastCheckedAtIsNow(me)).isTrue();
    }

    @Test
    void 모두_읽음_뒤에_들어온_추천은_다시_센다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);
        readAll(me).andExpect(status().isNoContent());

        recommend(me, position("서버"), "80", "new_posting", AFTER_READ_ALL);

        count(me).andExpect(jsonPath("$.data.unread").value(1));
        list(me)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].position.name").value("서버"))
                .andExpect(jsonPath("$.data[0].is_new").value(true))
                .andExpect(jsonPath("$.data[1].is_new").value(false));
    }

    @Test
    void 알림이_없어도_모두_읽음은_204() throws Exception {
        readAll(me).andExpect(status().isNoContent());

        assertThat(lastCheckedAtIsNow(me)).isTrue();
    }

    @Test
    void 두_번_눌러도_괜찮다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);

        readAll(me).andExpect(status().isNoContent());
        readAll(me).andExpect(status().isNoContent());

        count(me).andExpect(jsonPath("$.data.unread").value(0));
    }

    @Test
    void 마지막_확인_시각은_뒤로_가지_않는다() throws Exception {
        jdbc.update("UPDATE users SET last_checked_at = now() + interval '1 day' WHERE id = ?", me);
        OffsetDateTime before = lastCheckedAt(me);

        readAll(me).andExpect(status().isNoContent());

        assertThat(lastCheckedAt(me)).isEqualTo(before);
    }

    @Test
    void 모두_읽음은_내_것만_바뀌고_남의_알림_숫자는_그대로() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);
        recommend(other, position("서버"), "90", "new_posting", AFTER_CHECK);
        OffsetDateTime othersBefore = lastCheckedAt(other);

        readAll(me).andExpect(status().isNoContent());

        count(me).andExpect(jsonPath("$.data.unread").value(0));
        count(other).andExpect(jsonPath("$.data.unread").value(1));
        assertThat(lastCheckedAt(other)).isEqualTo(othersBefore);
    }

    @Test
    void 모두_읽음은_다른_회원_칸과_알림_설정을_건드리지_않는다() throws Exception {
        String userBefore = userRowWithoutLastChecked(me);
        String alertBefore = alertSettings(me);

        readAll(me).andExpect(status().isNoContent());

        assertThat(userRowWithoutLastChecked(me)).isEqualTo(userBefore);
        assertThat(alertSettings(me)).isEqualTo(alertBefore);
    }

    // 목록

    @Test
    void 목록_한_줄의_모양() throws Exception {
        Long positionId = position("백엔드");
        recommend(me, positionId, "86.5", "new_posting", "'2026-12-20T03:00:00Z'");
        jdbc.update("UPDATE users SET last_checked_at = '2026-12-19T12:00:00Z' WHERE id = ?", me);

        list(me)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].score").value(86.5))
                .andExpect(jsonPath("$.data[0].is_new").value(true))
                .andExpect(jsonPath("$.data[0].position.id").value(positionId))
                .andExpect(jsonPath("$.data[0].position.name").value("백엔드"))
                .andExpect(jsonPath("$.data[0].job_posting.id").value(postingId))
                .andExpect(jsonPath("$.data[0].job_posting.title").value("[알림테스트] 백엔드 개발자 채용"))
                .andExpect(jsonPath("$.data[0].job_posting.deadline").value("2027-01-31T23:59:59+09:00"))
                .andExpect(jsonPath("$.data[0].job_posting.status").value("open"))
                .andExpect(jsonPath("$.data[0].job_posting.company.id").value(companyId))
                .andExpect(jsonPath("$.data[0].job_posting.company.name").value("(주)알림테스트"))
                .andExpect(jsonPath("$.data[0].created_at").value("2026-12-20T12:00:00+09:00"))
                .andExpect(jsonPath("$.last_checked_at").value("2026-12-19T21:00:00+09:00"))
                // 내부 칸은 안 나간다
                .andExpect(jsonPath("$.data[0].reason").doesNotExist())
                .andExpect(jsonPath("$.data[0].resume_id").doesNotExist())
                .andExpect(jsonPath("$.data[0].user_id").doesNotExist());
    }

    @Test
    void 점수가_정수여도_숫자로_나온다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);

        list(me).andExpect(jsonPath("$.data[0].score").value(90.0));
    }

    @Test
    void 마감일이_없는_공고도_나온다() throws Exception {
        Long noDeadline = posting("NOTI-2", "[알림테스트] 상시 채용", "open", "NULL");
        recommend(me, position(noDeadline, "상시"), "90", "new_posting", AFTER_CHECK);

        list(me)
                .andExpect(jsonPath("$.data[0].job_posting.title").value("[알림테스트] 상시 채용"))
                .andExpect(jsonPath("$.data[0].job_posting.deadline").doesNotExist());
    }

    @Test
    void 읽은_알림도_목록에_남고_is_new로_구분한다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);
        recommend(me, position("서버"), "80", "new_posting", BEFORE_CHECK);

        list(me)
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].position.name").value("백엔드"))
                .andExpect(jsonPath("$.data[0].is_new").value(true))
                .andExpect(jsonPath("$.data[1].position.name").value("서버"))
                .andExpect(jsonPath("$.data[1].is_new").value(false));
    }

    @Test
    void 목록도_알림_조건에_맞는_것만() throws Exception {
        recommend(me, position("백엔드"), "86.5", "new_posting", AFTER_CHECK);   // ✔
        recommend(me, position("데이터"), "69.99", "new_posting", AFTER_CHECK); // 기준 미만
        recommend(me, position("프론트"), "95", "recalculated", AFTER_CHECK);   // 다시 계산
        recommend(other, position("모바일"), "99", "new_posting", AFTER_CHECK); // 남의 추천

        list(me)
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].position.name").value("백엔드"));
    }

    @Test
    void 목록은_최근에_생긴_것부터이고_같은_시각이면_점수_높은_것부터() throws Exception {
        recommend(me, position("가"), "75", "new_posting", "now() - interval '3 hours'");
        recommend(me, position("나"), "80", "new_posting", "now() - interval '1 hour'");
        recommend(me, position("다"), "95", "new_posting", "now() - interval '1 hour'");
        recommend(me, position("라"), "99", "new_posting", BEFORE_CHECK);

        list(me)
                .andExpect(jsonPath("$.data[*].position.name").value(org.hamcrest.Matchers.contains("다", "나", "가", "라")));
    }

    @Test
    void 목록은_최근_50개까지() throws Exception {
        jdbc.update("""
                INSERT INTO positions (job_posting_id, name)
                SELECT ?, '부문' || g FROM generate_series(1, 51) g
                """, postingId);
        jdbc.update("""
                INSERT INTO recommendations (user_id, position_id, score, reason, created_at)
                SELECT ?, id, 80, 'new_posting', now() - (substring(name from 3)::int * interval '1 minute')
                FROM positions WHERE job_posting_id = ?
                """, me, postingId);

        list(me)
                .andExpect(jsonPath("$.data.length()").value(50))
                .andExpect(jsonPath("$.data[0].position.name").value("부문1"))
                .andExpect(jsonPath("$.data[49].position.name").value("부문50"));
        count(me).andExpect(jsonPath("$.data.unread").value(51));   // 🔔 숫자는 자르지 않는다
    }

    @Test
    void 목록을_열기만_해서는_읽음_처리되지_않는다() throws Exception {
        recommend(me, position("백엔드"), "90", "new_posting", AFTER_CHECK);
        OffsetDateTime before = lastCheckedAt(me);

        list(me).andExpect(status().isOk());

        assertThat(lastCheckedAt(me)).isEqualTo(before);
        count(me).andExpect(jsonPath("$.data.unread").value(1));
    }

    @Test
    void 모두_읽음_뒤_목록의_last_checked_at은_서울_시각() throws Exception {
        readAll(me).andExpect(status().isNoContent());

        list(me)
                .andExpect(jsonPath("$.data.length()").value(0))
                .andExpect(jsonPath("$.last_checked_at").value(endsWith("+09:00")));
    }

    // 못 쓰는 사람

    @ParameterizedTest
    @ValueSource(strings = {"/notifications/count", "/notifications"})
    void 토큰이_없으면_401(String url) throws Exception {
        mvc.perform(get(url))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 토큰이_없으면_모두_읽음도_401이고_안_바뀐다() throws Exception {
        OffsetDateTime before = lastCheckedAt(me);

        mvc.perform(post("/notifications/read-all"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        assertThat(lastCheckedAt(me)).isEqualTo(before);
    }

    @Test
    void 탈퇴한_회원이면_셋_다_401() throws Exception {
        jdbc.update("DELETE FROM users WHERE id = ?", me);

        count(me).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        list(me).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
        readAll(me).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void 모두_읽음을_GET으로_부르면_405() throws Exception {
        mvc.perform(get("/notifications/read-all").header(HttpHeaders.AUTHORIZATION, bearer(me)))
                .andExpect(status().isMethodNotAllowed());
    }

    // 보조 함수

    private static ProfileRequest form() {
        return new ProfileRequest(List.of("84"), null, List.of("101010"), 0, null, "대졸", null,
                List.of("Java"), null);
    }

    private Long posting(String externalId, String title, String status, String deadlineSql) {
        return jdbc.queryForObject("""
                INSERT INTO job_postings (company_id, external_id, url, title, status, deadline)
                VALUES (?, ?, 'https://example.com/' || ?, ?, ?, %s) RETURNING id
                """.formatted(deadlineSql), Long.class, companyId, externalId, externalId, title, status);
    }

    private Long position(String name) {
        return position(postingId, name);
    }

    private Long position(Long jobPostingId, String name) {
        return jdbc.queryForObject("INSERT INTO positions (job_posting_id, name) VALUES (?, ?) RETURNING id",
                Long.class, jobPostingId, name);
    }

    /** 5-05 배치가 만들 추천 줄을 흉내 낸다 */
    private void recommend(Long userId, Long positionId, String score, String reason, String createdAtSql) {
        jdbc.update("""
                INSERT INTO recommendations (user_id, position_id, score, reason, created_at)
                VALUES (?, ?, ?::numeric, ?, %s)
                """.formatted(createdAtSql), userId, positionId, score, reason);
    }

    private String bearer(Long userId) {
        return "Bearer " + jwtProvider.issue(userId);
    }

    private ResultActions count(Long userId) throws Exception {
        return mvc.perform(get("/notifications/count").header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private ResultActions list(Long userId) throws Exception {
        return mvc.perform(get("/notifications").header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    private ResultActions readAll(Long userId) throws Exception {
        return mvc.perform(post("/notifications/read-all").header(HttpHeaders.AUTHORIZATION, bearer(userId)));
    }

    /** 2-04 알림 설정 API 로 바꾼다 (실제 화면과 같은 길) */
    private void changeAlert(Long userId, String body) throws Exception {
        mvc.perform(patch("/me/alert-settings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
        em.flush();
    }

    private OffsetDateTime lastCheckedAt(Long userId) {
        return jdbc.queryForObject("SELECT last_checked_at FROM users WHERE id = ?", OffsetDateTime.class, userId);
    }

    /** 이 트랜잭션의 now() 로 찍혔는지 */
    private boolean lastCheckedAtIsNow(Long userId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT last_checked_at = now() FROM users WHERE id = ?", Boolean.class, userId));
    }

    private String userRowWithoutLastChecked(Long userId) {
        return jdbc.queryForObject("SELECT (to_jsonb(u) - 'last_checked_at')::text FROM users u WHERE id = ?",
                String.class, userId);
    }

    private String alertSettings(Long userId) {
        return jdbc.queryForObject("""
                SELECT alert_enabled || ',' || alert_min_score FROM user_profiles WHERE user_id = ?
                """, String.class, userId);
    }
}
