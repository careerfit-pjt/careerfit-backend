package com.careerfit.posting.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.careerfit.posting.dto.CompanyData;
import com.careerfit.posting.dto.JobPostingData;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** 폴더에서 companies.json, postings.json 읽기. 모양은 resources/sample 과 같음 */
@Component
@RequiredArgsConstructor
public class PostingFileReader {

    private final JsonMapper jsonMapper;

    public List<CompanyData> readCompanies(Path dir) {
        return read(dir.resolve("companies.json"), new TypeReference<>() {});
    }

    public List<JobPostingData> readPostings(Path dir) {
        return read(dir.resolve("postings.json"), new TypeReference<>() {});
    }

    private <T> List<T> read(Path file, TypeReference<List<T>> type) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("데이터 파일이 없어요: " + file.toAbsolutePath());
        }
        return jsonMapper.readValue(file, type);
    }
}
