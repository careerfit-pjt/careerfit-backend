package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.careerfit.global.aiclient.ResumeParseResult;
import com.careerfit.global.aiclient.ResumeParserClient;
import com.careerfit.member.dto.ProfileRequest;
import com.careerfit.member.service.ProfileService;
import com.careerfit.recommend.dto.RecalculationNeededEvent;
import com.careerfit.resume.service.PdfUpload;
import com.careerfit.resume.service.ResumeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 가입 폼 · 대표 이력서가 바뀌는 곳이 다시 계산을 부르는지 (5-01) */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class RecalculationEventTest {

    @Autowired
    ApplicationEvents events;

    @Autowired
    ProfileService profileService;

    @Autowired
    ResumeService resumeService;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    ResumeParserClient resumeParser;

    Long userId;

    @BeforeEach
    void setUp() {
        given(resumeParser.parse(any())).willReturn(ResumeParseResult.failed("no_text"));
        userId = jdbc.queryForObject("""
                INSERT INTO users (email, name, password_hash) VALUES ('recalc-event@test.careerfit', '가짜', 'x') RETURNING id
                """, Long.class);
    }

    @Test
    void 가입_폼을_저장하면_부른다() {
        profileService.save(userId, new ProfileRequest(List.of("84"), null, List.of("101000"), null, null, null, null,
                List.of("Java"), null));

        assertThat(recalculations()).containsExactly(userId);
    }

    @Test
    void 첫_이력서가_자동으로_대표가_되면_부르고_두_번째는_안_부른다() {
        upload("첫 이력서");
        assertThat(recalculations()).containsExactly(userId);

        events.clear();
        upload("두 번째");
        assertThat(recalculations()).isEmpty();
    }

    @Test
    void 대표를_정하면_부른다() {
        upload("첫 이력서");
        Long second = upload("두 번째");
        events.clear();

        resumeService.setPrimary(userId, second);

        assertThat(recalculations()).containsExactly(userId);
    }

    @Test
    void 대표_이력서를_지우면_부르고_대표가_아니면_안_부른다() {
        Long primary = upload("대표");
        Long other = upload("다른 것");
        events.clear();

        resumeService.delete(userId, other);
        assertThat(recalculations()).isEmpty();

        resumeService.delete(userId, primary);
        assertThat(recalculations()).containsExactly(userId);
    }

    private Long upload(String title) {
        MockMultipartFile file = new MockMultipartFile("file", "resume.pdf", "application/pdf", "%PDF-1.7\n가짜 이력서".getBytes(StandardCharsets.UTF_8));
        return resumeService.upload(userId, PdfUpload.of(file, title)).id();
    }

    private List<Long> recalculations() {
        return events.stream(RecalculationNeededEvent.class).map(RecalculationNeededEvent::userId).toList();
    }
}
