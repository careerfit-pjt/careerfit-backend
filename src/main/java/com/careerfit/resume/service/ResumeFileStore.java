package com.careerfit.resume.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 이력서 PDF 를 서버 디스크에 저장 · 삭제 (2-08).
 * 위치: {careerfit.storage.dir}/resumes/{이력서 번호}.pdf, DB file_url 에는 /files/resumes/{번호}.pdf 를 저장한다.
 * 나중에 S3 같은 곳으로 옮기면 이 클래스만 바꾸면 된다. 3-04(PDF → 줄)는 open() 으로 파일을 읽는다.
 */
@Slf4j
@Component
public class ResumeFileStore {

    static final String URL_PREFIX = "/files/resumes/";

    private final Path dir;

    public ResumeFileStore(@Value("${careerfit.storage.dir}") String storageDir) {
        this.dir = Path.of(storageDir).toAbsolutePath().normalize().resolve("resumes");
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new IllegalStateException("이력서 저장 폴더를 만들 수 없어요: " + dir, e);
        }
    }

    /** 임시 파일에 다 쓴 뒤 이름을 바꿔서, 쓰다 만 파일이 {번호}.pdf 로 남지 않게 한다 */
    public String save(Long resumeId, InputStream content) {
        Path target = pathOf(resumeId);
        Path temp = null;
        try {
            temp = Files.createTempFile(dir, resumeId + "-", ".tmp");
            Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            return URL_PREFIX + resumeId + ".pdf";
        } catch (IOException e) {
            deleteQuietly(temp);
            throw new UncheckedIOException("이력서 파일 저장 실패: " + resumeId, e);
        }
    }

    public Optional<Path> open(Long resumeId) {
        Path path = pathOf(resumeId);
        return Files.isRegularFile(path) ? Optional.of(path) : Optional.empty();
    }

    /** 지우다 실패해도 이력서 삭제는 끝난 것으로 본다 (파일만 남음 → 로그로 확인) */
    public void delete(Long resumeId) {
        deleteQuietly(pathOf(resumeId));
    }

    private Path pathOf(Long resumeId) {
        return dir.resolve(resumeId + ".pdf");
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("이력서 파일 삭제 실패: {}", path, e);
        }
    }
}
