package com.careerfit.resume.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.springframework.web.multipart.MultipartFile;

/**
 * 업로드 요청 검사 (2-08). 통과하면 저장할 제목이 정해진다.
 * - 파일: 비었으면 400, 10MB 넘으면 413 FILE_TOO_LARGE, PDF 가 아니면 415 NOT_PDF
 * - PDF 인지는 확장자 · Content-Type 이 아니라 파일 앞 5바이트(%PDF-)로 본다 (둘 다 바꿔서 보낼 수 있음)
 * - 제목: 필수 (없거나 빈칸이면 400), 앞뒤 공백 빼고 100자까지, 제어 문자(\u0000, 줄바꿈 등)는 400
 */
public record PdfUpload(MultipartFile file, String title) {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    static final int TITLE_MAX = 100;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    public static PdfUpload of(MultipartFile file, String title) {
        if (file == null || file.isEmpty()) {
            throw invalid("file", "PDF 파일을 골라 주세요.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        if (!startsWithPdfMagic(file)) {
            throw new BusinessException(ErrorCode.NOT_PDF);
        }
        return new PdfUpload(file, titleOf(title));
    }

    private static boolean startsWithPdfMagic(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return Arrays.equals(in.readNBytes(PDF_MAGIC.length), PDF_MAGIC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String titleOf(String title) {
        if (title == null || title.isBlank()) {
            throw invalid("title", "제목을 입력해 주세요.");
        }
        String trimmed = title.strip();
        // \u0000 은 PostgreSQL 이 저장하지 못하고(500), 줄바꿈 등은 PDF 응답 헤더(파일 이름)에 들어가므로 막는다
        if (trimmed.chars().anyMatch(Character::isISOControl)) {
            throw invalid("title", "제목에 쓸 수 없는 문자가 있어요.");
        }
        // 이모지 같은 글자도 1자로 센다 (수정 버전 제목 @CodePointLength, 화면이 자르는 기준과 같게)
        if (trimmed.codePointCount(0, trimmed.length()) > TITLE_MAX) {
            throw invalid("title", "제목은 " + TITLE_MAX + "자까지 쓸 수 있어요.");
        }
        return trimmed;
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, Map.<String, Object>of(field, message));
    }
}
