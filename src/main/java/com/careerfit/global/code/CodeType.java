package com.careerfit.global.code;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 코드표 종류 (2-07). value 는 GET /codes?type= 에 쓰는 값이고, 파일은 resources/codes/{value}.json.
 */
public enum CodeType {

    JOB("job"),
    REGION("region"),
    INDUSTRY("industry"),
    EDUCATION("education"),
    JOB_TYPE("job_type");

    private final String value;

    CodeType(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    String fileName() {
        return "codes/" + value + ".json";
    }

    public static Optional<CodeType> from(String value) {
        return Arrays.stream(values())
                .filter(type -> type.value.equals(value))
                .findFirst();
    }

    /** 에러 문구용: "job, region, industry, education, job_type" */
    public static String allValues() {
        return Arrays.stream(values()).map(CodeType::value).collect(Collectors.joining(", "));
    }
}
