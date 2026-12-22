package com.careerfit.posting.service;

import java.nio.file.Path;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** import-data 프로필로 켰을 때만 가져오기를 한 번 실행한다 (2-01) */
@Component
@Profile("import-data")
@Order(1)
@RequiredArgsConstructor
public class PostingImportRunner implements CommandLineRunner {

    private final PostingImportService importService;

    @Value("${careerfit.import.dir}")
    private String dir;

    @Override
    public void run(String... args) {
        importService.importFrom(Path.of(dir));
    }
}
