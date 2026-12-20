package com.careerfit.resume.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PdfUploadTest {

    static final byte[] PDF = "%PDF-1.7\n샘플 이력서".getBytes(StandardCharsets.UTF_8);

    static MockMultipartFile pdf(String filename, byte[] content) {
        return new MockMultipartFile("file", filename, "application/pdf", content);
    }

    @Test
    void 제목을_보내면_앞뒤_공백만_빼고_쓴다() {
        assertThat(PdfUpload.of(pdf("a.pdf", PDF), "  2026 하반기 백엔드 ").title()).isEqualTo("2026 하반기 백엔드");
    }

    @Test
    void 제목이_없으면_파일_이름에서_pdf를_뺀다() {
        assertThat(PdfUpload.of(pdf("김지원_이력서.PDF", PDF), null).title()).isEqualTo("김지원_이력서");
        assertThat(PdfUpload.of(pdf("C:\\Users\\me\\백엔드.pdf", PDF), "  ").title()).isEqualTo("백엔드");
        assertThat(PdfUpload.of(pdf(".pdf", PDF), null).title()).isEqualTo("이력서");
        assertThat(PdfUpload.of(pdf("", PDF), null).title()).isEqualTo("이력서");
    }

    @Test
    void 파일_이름이_길면_100자로_자른다() {
        assertThat(PdfUpload.of(pdf("가".repeat(150) + ".pdf", PDF), null).title()).hasSize(100);
    }

    @Test
    void 보낸_제목이_100자를_넘으면_400() {
        assertThatThrownBy(() -> PdfUpload.of(pdf("a.pdf", PDF), "가".repeat(101)))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(e.getDetails()).containsKey("title");
                });
    }

    @Test
    void 파일이_없거나_비었으면_400() {
        for (MockMultipartFile file : new MockMultipartFile[]{null, pdf("a.pdf", new byte[0])}) {
            assertThatThrownBy(() -> PdfUpload.of(file, null))
                    .isInstanceOfSatisfying(BusinessException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                        assertThat(e.getDetails()).containsEntry("file", "PDF 파일을 골라 주세요.");
                    });
        }
    }

    @Test
    void 크기가_10MB를_넘으면_413() {
        byte[] big = Arrays.copyOf(PDF, (int) PdfUpload.MAX_BYTES + 1);
        assertThatThrownBy(() -> PdfUpload.of(pdf("a.pdf", big), null))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TOO_LARGE));

        byte[] limit = Arrays.copyOf(PDF, (int) PdfUpload.MAX_BYTES);
        assertThat(PdfUpload.of(pdf("a.pdf", limit), null).title()).isEqualTo("a");
    }

    @Test
    void 확장자가_pdf여도_내용이_PDF가_아니면_415() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n'};
        for (byte[] content : new byte[][]{png, "%PD".getBytes(StandardCharsets.US_ASCII)}) {
            assertThatThrownBy(() -> PdfUpload.of(pdf("resume.pdf", content), null))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_PDF));
        }
    }
}
