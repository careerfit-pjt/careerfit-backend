package com.careerfit.resume.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.resume.dto.ResumeDetailResponse;
import com.careerfit.resume.dto.ResumeItemResponse;
import com.careerfit.resume.dto.ResumeSummaryResponse;
import com.careerfit.resume.dto.ResumeUploadResponse;
import com.careerfit.resume.service.PdfUpload;
import com.careerfit.resume.service.ResumeService;
import com.careerfit.resume.service.ResumeService.ResumeFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 요청 모양 · 응답 모양 · 상태 코드 확인. DB 없이 돌고, 서비스는 가짜로 바꿔 둔다 */
@WebMvcTest(ResumeController.class)
class ResumeControllerTest {

    static final byte[] PDF = "%PDF-1.7\n샘플".getBytes();

    static final ResumeSummaryResponse SUMMARY = new ResumeSummaryResponse(
            31L, "2026 하반기 백엔드", "/files/resumes/31.pdf", false, 0,
            OffsetDateTime.parse("2026-12-21T10:00:00+09:00"), false);

    @Autowired
    MockMvc mvc;

    @Autowired
    JwtProvider jwtProvider;

    @MockitoBean
    ResumeService resumeService;

    String bearer() {
        return "Bearer " + jwtProvider.issue(7L);
    }

    @Test
    void 업로드하면_201과_명세_모양() throws Exception {
        given(resumeService.upload(eq(7L), any())).willReturn(ResumeUploadResponse.of(SUMMARY, "failed", "no_text"));

        mvc.perform(multipart("/resumes")
                        .file(new MockMultipartFile("file", "resume.pdf", "application/pdf", PDF))
                        .param("title", "2026 하반기 백엔드")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(31))
                .andExpect(jsonPath("$.data.title").value("2026 하반기 백엔드"))
                .andExpect(jsonPath("$.data.file_url").value("/files/resumes/31.pdf"))
                .andExpect(jsonPath("$.data.is_primary").value(false))
                .andExpect(jsonPath("$.data.items_count").value(0))
                .andExpect(jsonPath("$.data.created_at").value("2026-12-21T10:00:00+09:00"))
                .andExpect(jsonPath("$.data.parse_status").value("failed"))
                .andExpect(jsonPath("$.data.parse_reason").value("no_text"));

        ArgumentCaptor<PdfUpload> captor = ArgumentCaptor.forClass(PdfUpload.class);
        verify(resumeService).upload(eq(7L), captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().title()).isEqualTo("2026 하반기 백엔드");
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        mvc.perform(multipart("/resumes").file(new MockMultipartFile("file", "a.pdf", "application/pdf", PDF)))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/resumes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/files/resumes/31.pdf")).andExpect(status().isUnauthorized());
        verifyNoInteractions(resumeService);
    }

    @Test
    void PDF가_아니면_415_NOT_PDF() throws Exception {
        mvc.perform(multipart("/resumes")
                        .file(new MockMultipartFile("file", "photo.pdf", "application/pdf", new byte[]{1, 2, 3, 4, 5}))
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("NOT_PDF"));
        verifyNoInteractions(resumeService);
    }

    @Test
    void 파일_없이_보내면_400_file() throws Exception {
        mvc.perform(multipart("/resumes").param("title", "x").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.file").value("PDF 파일을 골라 주세요."));

        mvc.perform(post("/resumes").contentType(MediaType.APPLICATION_JSON).content("{}")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.file").exists());
        verifyNoInteractions(resumeService);
    }

    @Test
    void 상세는_명세_모양_남의_것은_403_없으면_404() throws Exception {
        given(resumeService.detail(7L, 31L)).willReturn(new ResumeDetailResponse(
                31L, "2026 하반기 백엔드", "/files/resumes/31.pdf", true, false,
                List.of(new ResumeItemResponse(301L, "project", "Spring Boot로 동아리 예약 서비스 개발"),
                        new ResumeItemResponse(302L, "career", "학과 전산실 근로 6개월"))));

        mvc.perform(get("/resumes/31").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(31))
                .andExpect(jsonPath("$.data.title").value("2026 하반기 백엔드"))
                .andExpect(jsonPath("$.data.file_url").value("/files/resumes/31.pdf"))
                .andExpect(jsonPath("$.data.is_primary").value(true))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(301))
                .andExpect(jsonPath("$.data.items[0].type").value("project"))
                .andExpect(jsonPath("$.data.items[0].content").value("Spring Boot로 동아리 예약 서비스 개발"))
                .andExpect(jsonPath("$.data.items[1].type").value("career"));

        given(resumeService.detail(7L, 32L)).willThrow(new BusinessException(ErrorCode.FORBIDDEN));
        mvc.perform(get("/resumes/32").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        given(resumeService.detail(7L, 33L)).willThrow(new BusinessException(ErrorCode.NOT_FOUND));
        mvc.perform(get("/resumes/33").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());

        mvc.perform(get("/resumes/31")).andExpect(status().isUnauthorized());
        mvc.perform(get("/resumes/abc").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void 줄을_나눴으면_parse_status_ok_이고_parse_reason_은_null() throws Exception {
        given(resumeService.upload(eq(7L), any())).willReturn(ResumeUploadResponse.of(SUMMARY, "ok", null));

        mvc.perform(multipart("/resumes")
                        .file(new MockMultipartFile("file", "resume.pdf", "application/pdf", PDF))
                        .param("title", "2026 하반기 백엔드")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.parse_status").value("ok"))
                .andExpect(jsonPath("$.data.parse_reason").doesNotExist());
    }

    @Test
    void ocr_칸은_업로드_상세_목록_응답에_늘_있다() throws Exception {
        ResumeSummaryResponse scanned = new ResumeSummaryResponse(
                32L, "스캔본", "/files/resumes/32.pdf", false, 1,
                OffsetDateTime.parse("2026-12-21T10:00:00+09:00"), true);
        given(resumeService.upload(eq(7L), any())).willReturn(ResumeUploadResponse.of(scanned, "ok", null));
        given(resumeService.list(7L)).willReturn(List.of(scanned, SUMMARY));
        given(resumeService.detail(7L, 32L)).willReturn(ResumeDetailResponse.of(scanned, List.of()));

        mvc.perform(multipart("/resumes")
                        .file(new MockMultipartFile("file", "resume.pdf", "application/pdf", PDF))
                        .param("title", "스캔본")
                        .header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.ocr").value(true));
        mvc.perform(get("/resumes").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(jsonPath("$.data[0].ocr").value(true))
                .andExpect(jsonPath("$.data[1].ocr").value(false));   // false 도 빠지지 않고 나옴
        mvc.perform(get("/resumes/32").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(jsonPath("$.data.ocr").value(true));
    }

    @Test
    void 목록() throws Exception {
        given(resumeService.list(7L)).willReturn(List.of(SUMMARY));

        mvc.perform(get("/resumes").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(31))
                .andExpect(jsonPath("$.data[0].is_primary").value(false));
    }

    @Test
    void 삭제는_204_남의_것은_403_없으면_404() throws Exception {
        mvc.perform(delete("/resumes/31").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(resumeService).delete(7L, 31L);

        willThrow(new BusinessException(ErrorCode.FORBIDDEN)).given(resumeService).delete(7L, 32L);
        mvc.perform(delete("/resumes/32").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        willThrow(new BusinessException(ErrorCode.NOT_FOUND)).given(resumeService).delete(7L, 33L);
        mvc.perform(delete("/resumes/33").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void file_url로_PDF를_받는다(@TempDir Path dir) throws Exception {
        Path pdf = Files.write(dir.resolve("31.pdf"), PDF);
        given(resumeService.file(7L, 31L)).willReturn(new ResumeFile("백엔드 이력서", pdf));

        mvc.perform(get("/files/resumes/31.pdf").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.startsWith("inline; filename=")))
                .andExpect(content().bytes(PDF));
    }

    @Test
    void 번호가_숫자가_아니면_404() throws Exception {
        mvc.perform(get("/files/resumes/abc.pdf").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(resumeService);
    }
}
