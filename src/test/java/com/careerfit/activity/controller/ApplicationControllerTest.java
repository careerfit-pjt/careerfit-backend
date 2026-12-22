package com.careerfit.activity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import com.careerfit.global.auth.JwtProvider;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** 진짜 DB 로 지원 현황 API 확인 (5-03) */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Transactional
class ApplicationControllerTest {

    // 나노초까지 있는 시각: DB 는 마이크로초까지만 저장하고 반올림하므로, 서버가 먼저 잘라야 응답과 DB 가 같다
    private static final Instant NOW = Instant.parse("2026-12-22T03:00:00.123456789Z"); // 서울 12:00
    private static final String NOW_SEOUL = "2026-12-22T12:00:00.123456+09:00";

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;

    @Autowired
    EntityManagerFactory emf;

    @TestBean
    Clock clock;

    static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    Long me;
    Long other;
    Long companyId;
    Long postingId;

    @BeforeEach
    void setUp() {
        me = insert("INSERT INTO users (email, name, password_hash) VALUES ('app-me@test.careerfit', '최효은', 'x') RETURNING id");
        other = insert("INSERT INTO users (email, name, password_hash) VALUES ('app-other@test.careerfit', '김지원', 'x') RETURNING id");
        companyId = insert("INSERT INTO companies (saramin_company_id, name) VALUES ('TEST-APP', '한빛은행') RETURNING id");
        postingId = posting("TEST-A1", "신입 IT 채용", "open");
    }

    // 추가

    @Test
    void 추가하면_201이고_단계를_안_보내면_지원_예정() throws Exception {
        create(me, "{\"job_posting_id\": %d}".formatted(postingId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.stage").value("planned"))
                .andExpect(jsonPath("$.data.stage_updated_at").value(NOW_SEOUL))
                .andExpect(jsonPath("$.data.next_event_at").value(nullValue()))
                .andExpect(jsonPath("$.data.needs_result_check").value(false))
                .andExpect(jsonPath("$.data.job_posting.id").value(postingId))
                .andExpect(jsonPath("$.data.job_posting.title").value("신입 IT 채용"))
                .andExpect(jsonPath("$.data.job_posting.status").value("open"))
                .andExpect(jsonPath("$.data.job_posting.company.id").value(companyId))
                .andExpect(jsonPath("$.data.job_posting.company.name").value("한빛은행"));
    }

    @Test
    void 단계와_일정을_같이_넣을_수_있고_시각은_서울로_나온다() throws Exception {
        create(me, "{\"job_posting_id\": %d, \"stage\": \"interview\", \"next_event_at\": \"2026-12-24T05:00:00Z\"}".formatted(postingId))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.stage").value("interview"))
                .andExpect(jsonPath("$.data.next_event_at").value("2026-12-24T14:00:00+09:00"));
    }

    @Test
    void 마감된_공고도_추가할_수_있다() throws Exception {
        create(me, "{\"job_posting_id\": %d}".formatted(posting("TEST-A2", "마감 공고", "closed")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.job_posting.status").value("closed"));
    }

    @Test
    void 같은_공고를_또_추가하면_409와_기존_번호이고_내용은_그대로() throws Exception {
        long id = created(me, postingId, "interview", null);

        String body = create(me, "{\"job_posting_id\": %d}".formatted(postingId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("APPLICATION_EXISTS"))
                .andReturn().getResponse().getContentAsString();

        assertThat(((Number) JsonPath.read(body, "$.error.details.existing_id")).longValue()).isEqualTo(id);
        list(me, "").andExpect(jsonPath("$.data[*].stage", contains("interview")));
    }

    @Test
    void 다른_회원은_같은_공고를_추가할_수_있다() throws Exception {
        created(me, postingId, null, null);

        create(other, "{\"job_posting_id\": %d}".formatted(postingId)).andExpect(status().isCreated());
    }

    @Test
    void 없는_공고는_404이고_공고를_안_보내면_400() throws Exception {
        create(me, "{\"job_posting_id\": %d}".formatted(Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("JOB_POSTING_NOT_FOUND"));
        create(me, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.job_posting_id").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"applied\"", "\"INTERVIEW\"", "\"\"", "\" planned\"", "1"})
    void 정해진_6개가_아닌_단계는_추가도_수정도_400(String stage) throws Exception {
        create(me, "{\"job_posting_id\": %d, \"stage\": %s}".formatted(postingId, stage))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.stage").exists());
        long id = created(me, postingId, null, null);
        update(me, id, "{\"stage\": %s}".formatted(stage))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.stage").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"\"", "\"   \"", "1766400000", "true", "\"내일\"", "\"2026-12-24\"", "\"2026-12-24T14:00:00\"", "\"+999999999-12-31T23:59:59Z\"", "\"1999-12-31T00:00:00+09:00\"", "5"})
    void 이상한_일정은_추가도_수정도_400(String time) throws Exception {
        create(me, "{\"job_posting_id\": %d, \"next_event_at\": %s}".formatted(postingId, time))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.next_event_at").exists());
        long id = created(me, postingId, null, null);
        update(me, id, "{\"next_event_at\": %s}".formatted(time))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.next_event_at").exists());
    }

    // 단계 · 일정 변경

    @Test
    void 단계가_바뀌면_변경_시각도_바뀌고_일정은_그대로() throws Exception {
        long id = created(me, postingId, "document", "2026-12-24T14:00:00+09:00");
        stageChangedAt(id, "2026-12-01T00:00:00Z");

        update(me, id, "{\"stage\": \"interview\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("interview"))
                .andExpect(jsonPath("$.data.stage_updated_at").value(NOW_SEOUL))
                .andExpect(jsonPath("$.data.next_event_at").value("2026-12-24T14:00:00+09:00"));
        assertThat(saved(id, "stage")).isEqualTo("interview");
    }

    @Test
    void 일정만_바꾸거나_같은_단계를_다시_보내면_변경_시각은_그대로() throws Exception {
        long id = created(me, postingId, "interview", null);
        stageChangedAt(id, "2026-12-01T00:00:00Z");

        update(me, id, "{\"next_event_at\": \"2026-12-24T14:00:00+09:00\"}")
                .andExpect(jsonPath("$.data.stage").value("interview"))
                .andExpect(jsonPath("$.data.next_event_at").value("2026-12-24T14:00:00+09:00"))
                .andExpect(jsonPath("$.data.stage_updated_at").value("2026-12-01T09:00:00+09:00"));
        update(me, id, "{\"stage\": \"interview\"}")
                .andExpect(jsonPath("$.data.stage_updated_at").value("2026-12-01T09:00:00+09:00"));
    }

    @Test
    void 일정을_null로_보내면_지워지고_안_보내면_그대로() throws Exception {
        long id = created(me, postingId, "interview", "2026-12-24T14:00:00+09:00");

        update(me, id, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.next_event_at").value("2026-12-24T14:00:00+09:00"));
        update(me, id, "{\"next_event_at\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stage").value("interview"))
                .andExpect(jsonPath("$.data.next_event_at").value(nullValue()));
        assertThat(saved(id, "next_event_at")).isNull();
    }

    @Test
    void 일정을_빈_글자로_보내면_400이고_일정은_그대로() throws Exception {
        long id = created(me, postingId, "interview", "2026-12-24T14:00:00+09:00");

        update(me, id, "{\"next_event_at\": \"\"}").andExpect(status().isBadRequest());

        assertThat(((java.sql.Timestamp) saved(id, "next_event_at")).toInstant())
                .isEqualTo(Instant.parse("2026-12-24T05:00:00Z"));
    }

    @Test
    void 응답의_단계_변경_시각은_DB에_저장된_값과_같다() throws Exception {
        long id = created(me, postingId, "document", null);
        assertThat(((java.sql.Timestamp) saved(id, "stage_updated_at")).toInstant())
                .isEqualTo(Instant.parse("2026-12-22T03:00:00.123456Z"));
        stageChangedAt(id, "2026-12-01T00:00:00Z");

        update(me, id, "{\"stage\": \"test\"}").andExpect(jsonPath("$.data.stage_updated_at").value(NOW_SEOUL));
        assertThat(((java.sql.Timestamp) saved(id, "stage_updated_at")).toInstant())
                .isEqualTo(Instant.parse("2026-12-22T03:00:00.123456Z"));
    }

    @Test
    void 공고는_바꿀_수_없다() throws Exception {
        long id = created(me, postingId, null, null);

        update(me, id, "{\"job_posting_id\": %d}".formatted(posting("TEST-A2", "다른 공고", "open")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.job_posting_id").exists());
    }

    // 결과 확인 표시

    @ParameterizedTest
    @CsvSource({
            "document,  2026-12-15T03:00:00Z, true",   // 딱 7일
            "document,  2026-12-15T03:00:01Z, false",  // 7일에서 1초 모자람
            "test,      2026-12-01T00:00:00Z, true",
            "interview, 2026-12-01T00:00:00Z, true",
            "planned,   2026-12-01T00:00:00Z, false",
            "passed,    2026-12-01T00:00:00Z, false",
            "failed,    2026-12-01T00:00:00Z, false",
    })
    void 결과를_기다리는_단계가_7일_지나면_확인_표시(String stage, String changedAt, boolean expected) throws Exception {
        long id = created(me, postingId, stage, null);
        stageChangedAt(id, changedAt);

        list(me, "").andExpect(jsonPath("$.data[0].needs_result_check").value(expected));
    }

    // 지원 현황 · 달력

    @Test
    void 날짜_없이_부르면_내_것_전체를_최근에_바뀐_순으로() throws Exception {
        long first = created(me, postingId, null, null);
        long second = created(me, posting("TEST-A2", "공고 2", "closed"), "interview", "2026-12-24T14:00:00+09:00");
        long third = created(me, posting("TEST-A3", "공고 3", "open"), null, null);
        created(other, postingId, null, null);
        stageChangedAt(second, "2026-12-01T00:00:00Z");

        list(me, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].id", contains((int) third, (int) first, (int) second)));
        list(me, "?from=&to=").andExpect(status().isOk()).andExpect(jsonPath("$.data", hasSize(3)));
    }

    @Test
    void 목록은_공고와_기업까지_쿼리_한_번에_읽는다() throws Exception {
        for (int i = 2; i <= 6; i++) {
            created(me, posting("TEST-A" + i, "공고 " + i, "open"), null, "2026-12-1" + i + "T10:00:00+09:00");
        }
        em.flush();
        em.clear();
        Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();

        stats.clear();
        list(me, "").andExpect(jsonPath("$.data", hasSize(5)));
        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);

        em.clear();
        stats.clear();
        list(me, "?from=2026-12-01").andExpect(jsonPath("$.data", hasSize(5)));
        assertThat(stats.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void 달력은_서울_날짜로_양쪽_끝을_포함하고_빠른_일정부터() throws Exception {
        long last = created(me, postingId, null, "2026-12-31T23:59:59+09:00");
        long first = created(me, posting("TEST-A2", "2", "open"), null, "2026-12-01T00:00:00+09:00");
        created(me, posting("TEST-A3", "3", "open"), null, "2026-11-30T23:59:59+09:00");
        created(me, posting("TEST-A4", "4", "open"), null, "2027-01-01T00:00:00+09:00");
        created(me, posting("TEST-A5", "일정 없음", "open"), null, null);
        created(other, postingId, null, "2026-12-10T10:00:00+09:00");

        list(me, "?from=2026-12-01&to=2026-12-31")
                .andExpect(jsonPath("$.data[*].id", contains((int) first, (int) last)));
        list(me, "?from=2026-12-31").andExpect(jsonPath("$.data", hasSize(2)));
        list(me, "?to=2026-12-01").andExpect(jsonPath("$.data", hasSize(2)));
    }

    @ParameterizedTest
    @CsvSource({
            "from=2026-12-31&to=2026-12-01, to",
            "from=abc, from",
            "to=2026-02-30, to",
            "to=9999-12-31, to",
    })
    void 이상한_기간은_400(String query, String field) throws Exception {
        list(me, "?" + query)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details." + field).exists());
    }

    // 삭제 · 권한

    @Test
    void 삭제하면_없어지고_같은_공고를_다시_추가할_수_있다() throws Exception {
        long id = created(me, postingId, null, null);

        send(delete("/applications/" + id), me).andExpect(status().isNoContent());

        list(me, "").andExpect(jsonPath("$.data", hasSize(0)));
        create(me, "{\"job_posting_id\": %d}".formatted(postingId)).andExpect(status().isCreated());
    }

    @Test
    void 남의_것은_403이고_바뀌지_않으며_없는_것은_404() throws Exception {
        long id = created(me, postingId, "document", null);

        update(other, id, "{\"stage\": \"failed\"}").andExpect(status().isForbidden());
        send(delete("/applications/" + id), other).andExpect(status().isForbidden());
        assertThat(saved(id, "stage")).isEqualTo("document");

        update(me, Long.MAX_VALUE, "{\"stage\": \"failed\"}").andExpect(status().isNotFound());
        send(delete("/applications/" + Long.MAX_VALUE), me).andExpect(status().isNotFound());
    }

    @Test
    void 로그인하지_않았거나_회원이_없으면_401() throws Exception {
        mvc.perform(get("/applications")).andExpect(status().isUnauthorized());
        create(Long.MAX_VALUE, "{\"job_posting_id\": %d}".formatted(postingId)).andExpect(status().isUnauthorized());
    }

    // 보조 함수

    private ResultActions create(Long userId, String json) throws Exception {
        return send(post("/applications").contentType(MediaType.APPLICATION_JSON).content(json), userId);
    }

    private ResultActions update(Long userId, long id, String json) throws Exception {
        return send(patch("/applications/" + id).contentType(MediaType.APPLICATION_JSON).content(json), userId);
    }

    private ResultActions list(Long userId, String query) throws Exception {
        return send(get("/applications" + query), userId);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Long userId) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.issue(userId)));
    }

    private long created(Long userId, Long jobPostingId, String stage, String nextEventAt) throws Exception {
        String json = "{\"job_posting_id\": %d, \"stage\": %s, \"next_event_at\": %s}"
                .formatted(jobPostingId, quote(stage), quote(nextEventAt));
        String body = create(userId, json).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private static String quote(String value) {
        return value == null ? null : "\"" + value + "\"";
    }

    /** 단계가 바뀐 시각을 과거로 돌린다 */
    private void stageChangedAt(long id, String time) {
        em.flush();
        jdbc.update("UPDATE applications SET stage_updated_at = ? WHERE id = ?", Timestamp.from(Instant.parse(time)), id);
        em.clear();
    }

    private Object saved(long id, String column) {
        em.flush();
        return jdbc.queryForMap("SELECT * FROM applications WHERE id = ?", id).get(column);
    }

    private Long posting(String externalId, String title, String status) {
        return insert("INSERT INTO job_postings (company_id, external_id, url, title, status) VALUES (?, ?, 'https://example.com', ?, ?) RETURNING id",
                companyId, externalId, title, status);
    }

    private Long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }
}
