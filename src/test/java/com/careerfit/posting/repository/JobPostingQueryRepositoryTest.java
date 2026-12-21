package com.careerfit.posting.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.careerfit.posting.dto.JobPostingSearchCondition;
import com.careerfit.posting.dto.JobPostingSummaryResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;

/**
 * 진짜 DB + 0-04 seed 로 목록 쿼리 확인 (2-10).
 * seed 공고 9개: 1006 만 closed, 나머지 8개 open. 필터 기대값은 seed-example.sql 의 각 공고 값을 보고 정했다.
 * 다른 공고가 섞이면 순서 · 개수를 확인할 수 없어서, seed 가 아닌 공고는 테스트 안에서만 지운다.
 * 테스트가 끝나면 @Transactional 이 전부 되돌리므로 로컬 DB 데이터는 그대로 남는다.
 */
@SpringBootTest
@Transactional
@Sql(scripts = "/db/seed/seed-example.sql",
        statements = "DELETE FROM job_postings WHERE external_id NOT LIKE 'SEED-%'")
class JobPostingQueryRepositoryTest {

    @Autowired
    JobPostingQueryRepository repository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 기본은_open_공고만_최신_게시순() {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(null, null, 1, 20);

        assertThat(externalIds(repository.findPage(condition, null))).containsExactly(
                "SEED-1009", "SEED-1008", "SEED-1007", "SEED-1005", "SEED-1003", "SEED-1004", "SEED-1002", "SEED-1001");
        assertThat(repository.count(condition)).isEqualTo(8);
    }

    @Test
    void 기업_이름이_붙고_마감일은_서울_시각으로_나온다() {
        JobPostingSummaryResponse first = repository.findPage(JobPostingSearchCondition.of(null, null, 1, 1), null).getFirst();

        assertThat(first.title()).isEqualTo("[샘플테크] DevOps 엔지니어");
        assertThat(first.company().name()).isEqualTo("(주)샘플테크");
        assertThat(first.company().id()).isEqualTo(
                jdbcTemplate.queryForObject("SELECT id FROM companies WHERE saramin_company_id = 'SEED-C001'", Long.class));
        assertThat(first.deadline()).hasToString("2027-02-15T23:59:59+09:00");
        assertThat(first.closeType()).isEqualTo("1");   // DB 에는 '마감일' 로 저장됨
        assertThat(first.status()).isEqualTo("open");
    }

    @Test
    void 마감순은_마감일_빠른_순이고_마감일_없는_공고는_맨_뒤() {
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(null, "deadline", 1, 20);

        // 1001 · 1005 는 마감일이 같아서 나중에 저장된 1005 가 먼저. 1003(채용시) · 1004(상시)는 마감일 없음
        assertThat(externalIds(repository.findPage(condition, null))).containsExactly(
                "SEED-1007", "SEED-1008", "SEED-1002", "SEED-1005", "SEED-1001", "SEED-1009", "SEED-1004", "SEED-1003");
    }

    @Test
    void status로_마감_공고를_고르거나_전체를_볼_수_있다() {
        JobPostingSearchCondition closed = JobPostingSearchCondition.of("closed", null, 1, 20);
        JobPostingSearchCondition all = JobPostingSearchCondition.of("all", null, 1, 20);

        assertThat(externalIds(repository.findPage(closed, null))).containsExactly("SEED-1006");
        assertThat(repository.count(closed)).isEqualTo(1);
        assertThat(repository.count(all)).isEqualTo(9);
    }

    @Test
    void 페이지를_나눠도_total은_전체_개수() {
        JobPostingSearchCondition second = JobPostingSearchCondition.of(null, null, 2, 3);
        JobPostingSearchCondition beyond = JobPostingSearchCondition.of(null, null, 4, 3);

        assertThat(externalIds(repository.findPage(second, null)))
                .containsExactly("SEED-1005", "SEED-1003", "SEED-1004");
        assertThat(repository.count(second)).isEqualTo(8);
        assertThat(repository.findPage(beyond, null)).isEmpty();
    }

    @Test
    void 로그인하면_내가_스크랩한_공고만_is_scrapped_true() {
        Long userId = jdbcTemplate.queryForObject("""
                INSERT INTO users (email, name, password_hash)
                VALUES ('list-test@careerfit.test', '목록테스트', 'not-a-real-hash') RETURNING id
                """, Long.class);
        jdbcTemplate.update("""
                INSERT INTO scraps (user_id, job_posting_id)
                SELECT ?, id FROM job_postings WHERE external_id = 'SEED-1008'
                """, userId);
        JobPostingSearchCondition condition = JobPostingSearchCondition.of(null, null, 1, 20);

        List<JobPostingSummaryResponse> mine = repository.findPage(condition, userId);
        List<JobPostingSummaryResponse> guest = repository.findPage(condition, null);

        assertThat(mine).filteredOn(JobPostingSummaryResponse::isScrapped)
                .extracting(JobPostingSummaryResponse::id).containsExactly(idOf("SEED-1008"));
        assertThat(guest).noneMatch(JobPostingSummaryResponse::isScrapped);
    }

    // ───────── 필터 · 검색 (2-10d 필터 조합 테스트) ─────────
    // seed open 공고 (최신순): 1009, 1008, 1007, 1005, 1003, 1004, 1002, 1001

    @Test
    void 지역은_배열이_하나라도_겹치면_통과() {
        // 102000(경기)을 가진 공고: 1003 [102000], 1005 [101000,101010,102000], 1007 [102000]
        assertThat(search(cond(null, List.of("102000"), null, null, null)))
                .containsExactly("SEED-1007", "SEED-1005", "SEED-1003");
        // 두 지역 중 하나만 겹쳐도 통과 → 101070 공고 + 102000 공고
        assertThat(search(cond(null, List.of("101070", "102000"), null, null, null)))
                .containsExactly("SEED-1009", "SEED-1007", "SEED-1005", "SEED-1003", "SEED-1002", "SEED-1001");
    }

    @Test
    void 직무와_고용형태도_배열_겹침() {
        assertThat(search(cond(null, null, List.of("92"), null, null)))
                .containsExactly("SEED-1004", "SEED-1002");
        // 1008 은 [정규직, 계약직] 이라 계약직으로도 나온다
        assertThat(search(cond(null, null, null, null, List.of("계약직"))))
                .containsExactly("SEED-1008", "SEED-1007");
    }

    @Test
    void 경력_new는_신입_지원_가능_공고만() {
        // min_years 0: 1002 신입, 1004 신입·경력, 1005 경력무관
        assertThat(search(cond(null, null, null, "new", null)))
                .containsExactly("SEED-1005", "SEED-1004", "SEED-1002");
    }

    @Test
    void 경력_exp는_신입만_뽑는_공고만_뺀다() {
        // 1002(0~0)만 빠지고 신입·경력 · 경력무관(max 없음)은 남는다
        assertThat(search(cond(null, null, null, "exp", null)))
                .containsExactly("SEED-1009", "SEED-1008", "SEED-1007", "SEED-1005", "SEED-1003", "SEED-1004", "SEED-1001");
    }

    @Test
    void 연차가_빈칸인_공고는_new에_안_나오고_exp에는_나온다() {
        // 수집 데이터에서 연차 숫자가 비어 있는 공고는 글자가 '경력' 이라 신입 공고가 아니다
        jdbcTemplate.update("""
                INSERT INTO job_postings (company_id, external_id, url, title, career, min_years, max_years, posted_at, status)
                SELECT id, 'TEST-CAREER-BLANK', 'https://example.com/test-career-blank', '[테스트] 연차 빈칸 공고',
                       '경력', NULL, NULL, '2026-12-20 09:00:00+09', 'open'
                FROM companies WHERE saramin_company_id = 'SEED-C001'
                """);

        assertThat(search(cond(null, null, null, "new", null)))
                .containsExactly("SEED-1005", "SEED-1004", "SEED-1002");
        assertThat(search(cond(null, null, null, "exp", null)))
                .containsExactly("TEST-CAREER-BLANK", "SEED-1009", "SEED-1008", "SEED-1007", "SEED-1005",
                        "SEED-1003", "SEED-1004", "SEED-1001");
    }

    @Test
    void 검색어는_제목_기업이름_키워드에서_대소문자_무시하고_찾는다() {
        // 제목에 백엔드: 1001 · 1005 · 1008 / 키워드에 백엔드: 1003 · 1004 · 1009
        assertThat(search(cond("백엔드", null, null, null, null)))
                .containsExactly("SEED-1009", "SEED-1008", "SEED-1005", "SEED-1003", "SEED-1004", "SEED-1001");
        assertThat(search(cond("하늘데이터", null, null, null, null)))   // 기업 이름
                .containsExactly("SEED-1007", "SEED-1003");
        assertThat(search(cond("devops", null, null, null, null)))      // 제목은 DevOps
                .containsExactly("SEED-1009");
    }

    @Test
    void 검색어의_퍼센트_밑줄은_글자_그대로_찾는다() {
        // 그대로 LIKE 에 넣으면 '%' 는 모든 공고와 맞는다
        assertThat(search(cond("%", null, null, null, null))).isEmpty();
        assertThat(search(cond("_", null, null, null, null))).isEmpty();
    }

    @Test
    void 필터를_모두_겹치면_전부_만족하는_공고만_나오고_total도_같다() {
        // API 검색 + 서울(101000) + 백엔드 직무(84) + 경력자 가능 + 정규직
        JobPostingSearchCondition condition = cond("API", List.of("101000"), List.of("84"), "exp", List.of("정규직"));

        assertThat(search(condition)).containsExactly("SEED-1008", "SEED-1005");
        assertThat(repository.count(condition)).isEqualTo(2);
    }

    @Test
    void 맞는_공고가_없으면_빈_목록과_total_0() {
        // 신입 가능 + 계약직 공고는 seed 에 없음
        JobPostingSearchCondition condition = cond(null, null, null, "new", List.of("계약직"));

        assertThat(repository.findPage(condition, null)).isEmpty();
        assertThat(repository.count(condition)).isZero();
    }

    @Test
    void 필터는_status와_같이_걸린다() {
        // 1006(가상물류)은 closed 라 기본(open)에서는 안 나오고 all 에서는 나온다
        assertThat(search(cond("가상물류", null, null, null, null))).isEmpty();
        assertThat(search(JobPostingSearchCondition.of("가상물류", null, null, null, null, "all", null, 1, 20)))
                .containsExactly("SEED-1006");
    }

    private JobPostingSearchCondition cond(String q, List<String> regions, List<String> roles,
                                           String career, List<String> jobTypes) {
        return JobPostingSearchCondition.of(q, regions, roles, career, jobTypes, null, null, 1, 50);
    }

    private List<String> search(JobPostingSearchCondition condition) {
        return externalIds(repository.findPage(condition, null));
    }

    private List<String> externalIds(List<JobPostingSummaryResponse> postings) {
        return postings.stream()
                .map(p -> jdbcTemplate.queryForObject(
                        "SELECT external_id FROM job_postings WHERE id = ?", String.class, p.id()))
                .toList();
    }

    private Long idOf(String externalId) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM job_postings WHERE external_id = ?", Long.class, externalId);
    }
}
