package com.careerfit.resume.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

/**
 * 업로드 요청 검사 (2-08). 통과하면 저장할 제목이 정해진다.
 * - 파일: 비었으면 400, 10MB 넘으면 413 FILE_TOO_LARGE, PDF 가 아니면 415 NOT_PDF
 * - PDF 인지는 확장자 · Content-Type 이 아니라 파일 앞 5바이트(%PDF-)로 본다 (둘 다 바꿔서 보낼 수 있음)
 * - 제목: 안 보내면 파일 이름(.pdf 뺀 것), 100자까지
 */
public record PdfUpload(MultipartFile file, String title) {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    static final int TITLE_MAX = 100;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final String DEFAULT_TITLE = "이력서";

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
        return new PdfUpload(file, titleOf(title, file.getOriginalFilename()));
    }

    private static boolean startsWithPdfMagic(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return Arrays.equals(in.readNBytes(PDF_MAGIC.length), PDF_MAGIC);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String titleOf(String title, String originalFilename) {
        if (title != null && !title.isBlank()) {
            String trimmed = title.strip();
            if (trimmed.length() > TITLE_MAX) {
                throw invalid("title", "제목은 " + TITLE_MAX + "자까지 쓸 수 있어요.");
            }
            return trimmed;
        }
        // 브라우저에 따라 경로가 붙어 오기도 해서 마지막 이름만 쓴다
        String name = StringUtils.getFilename(StringUtils.cleanPath(originalFilename == null ? "" : originalFilename));
        name = name == null ? "" : name.replaceFirst("(?i)\\.pdf$", "").strip();
        if (name.isEmpty()) {
            return DEFAULT_TITLE;
        }
        return name.length() > TITLE_MAX ? name.substring(0, TITLE_MAX) : name;
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, Map.<String, Object>of(field, message));
    }
}
