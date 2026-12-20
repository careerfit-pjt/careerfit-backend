package com.careerfit.resume.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import com.careerfit.resume.dto.ResumeSummaryResponse;
import com.careerfit.resume.service.PdfUpload;
import com.careerfit.resume.service.ResumeService;
import com.careerfit.resume.service.ResumeService.ResumeFile;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 이력서 업로드 · 목록 · 삭제 · PDF 보기 (2-08). 전부 로그인 필요 */
@RestController
@RequiredArgsConstructor
public class ResumeController {

    private final ResumeService resumeService;

    @PostMapping("/resumes")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ResumeSummaryResponse> upload(@LoginUser Long userId,
                                                     @RequestParam(value = "file", required = false) MultipartFile file,
                                                     @RequestParam(value = "title", required = false) String title) {
        return ApiResponse.of(resumeService.upload(userId, PdfUpload.of(file, title)));
    }

    @GetMapping("/resumes")
    public ApiResponse<List<ResumeSummaryResponse>> list(@LoginUser Long userId) {
        return ApiResponse.of(resumeService.list(userId));
    }

    @DeleteMapping("/resumes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginUser Long userId, @PathVariable Long id) {
        resumeService.delete(userId, id);
    }

    /** file_url(/files/resumes/{id}.pdf) 로 PDF 를 받음. 본인 것만. 브라우저에서 바로 열리게 inline */
    @GetMapping("/files/resumes/{id:\\d+}.pdf")
    public ResponseEntity<Resource> file(@LoginUser Long userId, @PathVariable Long id) {
        ResumeFile file = resumeService.file(userId, id);
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(file.title() + ".pdf", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(new FileSystemResource(file.path()));
    }
}
