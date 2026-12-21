package com.careerfit.resume.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ResumeFileStoreTest {

    @TempDir
    Path root;

    @Test
    void 번호_이름으로_저장하고_file_url을_돌려준다() throws Exception {
        ResumeFileStore store = new ResumeFileStore(root.toString());

        String url = store.save(31L, new ByteArrayInputStream(PdfUploadTest.PDF));

        assertThat(url).isEqualTo("/files/resumes/31.pdf");
        Path saved = root.resolve("resumes/31.pdf");
        assertThat(Files.readAllBytes(saved)).isEqualTo(PdfUploadTest.PDF);
        assertThat(store.open(31L)).contains(saved.toAbsolutePath().normalize());
        // 임시 파일이 남지 않음
        try (var files = Files.list(root.resolve("resumes"))) {
            assertThat(files).containsExactly(saved.toAbsolutePath().normalize());
        }
    }

    @Test
    void 지우면_없어지고_없는_파일을_지워도_에러가_안_난다() {
        ResumeFileStore store = new ResumeFileStore(root.toString());
        store.save(1L, new ByteArrayInputStream(PdfUploadTest.PDF));

        store.delete(1L);
        store.delete(2L);

        assertThat(store.open(1L)).isEmpty();
    }
}
