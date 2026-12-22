package com.careerfit.coverletter.controller;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import static org.hamcrest.Matchers.containsString;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.entity.Company;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.CompanyRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import com.careerfit.coverletter.repository.CoverLetterRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** 진짜 DB 로 자소서 API 확인 (2-05) */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CoverLetterControllerTest {

    private static final String CONTENT = "저는 학과 전산실에서 6개월 동안 일했습니다.";

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @Autowired
    UserRepository users;

    @Autowired
    CompanyRepository companies;

    @Autowired
    JobPostingRepository jobPostings;

    @MockitoSpyBean
    CoverLetterRepository coverLetters;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager em;


    String myToken;
    String otherToken;
    Long postingId;

    @BeforeEach
    void setUp() {
        Long me = users.save(new User("cover-letter-me@test.careerfit", "최효은", "hash")).getId();
        Long other = users.save(new User("cover-letter-other@test.careerfit", "김지원", "hash")).getId();
        myToken = jwtProvider.issue(me);
        otherToken = jwtProvider.issue(other);

        Company company = companies.save(Company.builder()
                .saraminCompanyId("TEST-CL-COMPANY")
                .name("한빛은행")
                .build());
        postingId = jobPostings.save(JobPosting.builder()
                .company(company)
                .externalId("TEST-CL-1")
                .url("https://example.com/TEST-CL-1")
                .title("2027 신입 IT 채용")
                .build()).getId();
    }

    @Test
    void 공고_자소서를_만들면_201이어야하고_공고_정보가_같이_나옴() throws Exception {
        create(myToken, postingId, "한빛은행 IT 자소서")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.title").value("한빛은행 IT 자소서"))
                .andExpect(jsonPath("$.data.content").value(CONTENT))
                .andExpect(jsonPath("$.data.job_posting.id").value(postingId))
                .andExpect(jsonPath("$.data.job_posting.title").value("2027 신입 IT 채용"))
                .andExpect(jsonPath("$.data.feedback_outdated").value(false))
                .andExpect(jsonPath("$.data.updated_at").isString());
    }

    @Test
    void 같은_공고에_두번째는_409이고_기존_번호를_줌() throws Exception {
        long firstId = idOf(create(myToken, postingId, "첫 번째"));

        String body = create(myToken, postingId, "두 번째")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("COVER_LETTER_EXISTS"))
                .andReturn().getResponse().getContentAsString();

        Number existingId = JsonPath.read(body, "$.error.details.existing_id");
        assertThat(existingId.longValue()).isEqualTo(firstId);
    }

    @Test
    void 공통_자소서는_여러_개_만들_수_있음() throws Exception {
        create(myToken, null, "공통 1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.job_posting").isEmpty());
        create(myToken, null, "공통 2")
                .andExpect(status().isCreated());
    }

    @Test
    void 동시에_저장해서_중복_확인을_지나쳐도_409() throws Exception {
        create(myToken, postingId, "먼저 저장된 것").andExpect(status().isCreated());
        // 중복 확인이 "없음"으로 나오게 해서, 동시에 통과한 상황을 만든다
        doReturn(Optional.empty()).when(coverLetters).findByUserIdAndJobPostingId(any(), any());

        create(myToken, postingId, "동시에 온 두 번째")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("COVER_LETTER_EXISTS"));
    }

    @Test
    void 없는_공고면_404() throws Exception {
        create(myToken, Long.MAX_VALUE, "없는 공고")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("JOB_POSTING_NOT_FOUND"));
    }

    @Test
    void 빈_제목은_400이고_칸별_메시지_줌() throws Exception {
        create(myToken, null, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.title").isString());
    }

    // 목록

    @Test
    void 목록은_전체_공고별_공통으로_거를_수_있고_남의_것은_안_나온다() throws Exception {
        create(myToken, postingId, "공고용");
        create(myToken, null, "공통 1");
        create(myToken, null, "공통 2");
        create(otherToken, null, "남의 공통");

        send(get("/cover-letters"), myToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));
        send(get("/cover-letters").param("job_posting_id", postingId.toString()), myToken)
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("공고용"))
                .andExpect(jsonPath("$.data[0].job_posting.title").value("2027 신입 IT 채용"))
                .andExpect(jsonPath("$.data[0].has_feedback").value(false))
                .andExpect(jsonPath("$.data[0].content").doesNotExist());
        send(get("/cover-letters").param("common", "true"), myToken)
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    // 상세, 수정, 삭제

    @Test
    void 새_자소서는_첨삭_기준_부문이_null() throws Exception {
        create(myToken, postingId, "첨삭 전")
                .andExpect(content().string(containsString("\"position\":null")));
    }

    @Test
    void 상세와_수정_응답에_첨삭_기준_부문이_나오고_숨긴_부문도_이름은_보인다() throws Exception {
        long id = idOf(create(myToken, postingId, "첨삭한 자소서"));
        Long positionId = jdbc.queryForObject(
                "INSERT INTO positions (job_posting_id, name) VALUES (?, 'IT 정보보안') RETURNING id", Long.class, postingId);
        jdbc.update("UPDATE cover_letters SET position_id = ? WHERE id = ?", positionId, id);
        em.clear();

        send(get("/cover-letters/" + id), myToken)
                .andExpect(jsonPath("$.data.position.id").value(positionId))
                .andExpect(jsonPath("$.data.position.name").value("IT 정보보안"));
        send(patch("/cover-letters/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json(null, "v2", "고친 본문")), myToken)
                .andExpect(jsonPath("$.data.position.name").value("IT 정보보안"));

        jdbc.update("UPDATE positions SET is_active = FALSE WHERE id = ?", positionId);
        em.clear();
        send(get("/cover-letters/" + id), myToken).andExpect(jsonPath("$.data.position.name").value("IT 정보보안"));

        // 공고 정리 등으로 부문이 지워지면 DB 가 position_id 를 비운다 (SET NULL)
        jdbc.update("DELETE FROM positions WHERE id = ?", positionId);
        em.clear();
        send(get("/cover-letters/" + id), myToken)
                .andExpect(content().string(containsString("\"position\":null")));
    }

    @Test
    void 수정하면_제목과_본문이_바뀐다() throws Exception {
        long id = idOf(create(myToken, postingId, "v1"));

        send(patch("/cover-letters/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json(null, "v2", "고친 본문")), myToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("v2"))
                .andExpect(jsonPath("$.data.content").value("고친 본문"))
                .andExpect(jsonPath("$.data.job_posting.id").value(postingId));
    }

    @Test
    void 수정에_공고_번호를_보내면_400이고_안_바뀐다() throws Exception {
        long id = idOf(create(myToken, postingId, "v1"));

        send(patch("/cover-letters/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json(postingId, "v2", "고친 본문")), myToken)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.job_posting_id").isString());

        send(get("/cover-letters/" + id), myToken)
                .andExpect(jsonPath("$.data.title").value("v1"));
    }

    @Test
    void 삭제하면_204이고_다시_보면_404() throws Exception {
        long id = idOf(create(myToken, null, "지울 것"));

        send(delete("/cover-letters/" + id), myToken)
                .andExpect(status().isNoContent());
        send(get("/cover-letters/" + id), myToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void 남의_자소서는_보기_수정_삭제_모두_403() throws Exception {
        long id = idOf(create(myToken, null, "내 자소서"));

        send(get("/cover-letters/" + id), otherToken)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        send(patch("/cover-letters/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json(null, "몰래 고침", "몰래 고침")), otherToken)
                .andExpect(status().isForbidden());
        send(delete("/cover-letters/" + id), otherToken)
                .andExpect(status().isForbidden());

        send(get("/cover-letters/" + id), myToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("내 자소서"));
    }

    @Test
    void 토큰이_없으면_401() throws Exception {
        mvc.perform(get("/cover-letters"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    // 보조 함수

    private ResultActions create(String token, Long jobPostingId, String title) throws Exception {
        return send(post("/cover-letters").contentType(MediaType.APPLICATION_JSON)
                .content(json(jobPostingId, title, CONTENT)), token);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private static long idOf(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private static String json(Long jobPostingId, String title, String content) {
        return """
                {"job_posting_id":%s,"title":"%s","content":"%s"}
                """.formatted(jobPostingId, title, content);
    }
}
