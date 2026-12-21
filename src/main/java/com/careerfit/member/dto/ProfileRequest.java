package com.careerfit.member.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerfit.global.code.CodeTable;
import com.careerfit.global.code.CodeType;
import com.careerfit.global.code.EducationLevel;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import tools.jackson.databind.annotation.JsonDeserialize;

/**
 * PUT /me/profile 요청 (2-07). 4단계 가입 폼을 마지막에 한 번에 보낸다. 알림 칸은 받지 않는다 (2-04).
 * toForm() 이 값을 검사 · 정리해서 ProfileForm 을 만든다. 틀린 칸이 있으면 400 VALIDATION_ERROR, details 에 칸별 문구를 모두 담는다.
 *
 * - 코드 칸(직무 · 지역 · 업종 · 고용 형태 · 학력)은 코드표(GET /codes)에 있는 값만 받는다.
 * - 태그 칸(기술 · 자격증)은 자유 입력이라 길이와 개수만 본다.
 * - 배열 값은 앞뒤 공백을 지우고 중복을 뺀다 (보낸 순서 유지). 빈 문자열 · null 항목은 400.
 */
public record ProfileRequest(
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> desiredRoles,
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> desiredIndustries,
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> desiredRegions,
        Integer careerYears,
        LocalDate graduationDate,
        @JsonDeserialize(using = StrictStringDeserializer.class) String educationLevel,
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> employmentTypes,
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> skills,
        @JsonDeserialize(contentUsing = StrictStringDeserializer.class) List<String> certificates
) {

    public static final int MAX_ROLES = 3;
    public static final int MAX_REGIONS = 10;
    public static final int MAX_INDUSTRIES = 10;
    public static final int MAX_TAGS = 30;
    public static final int MAX_TAG_LENGTH = 50;
    public static final int MAX_CAREER_YEARS = 50;

    public ProfileForm toForm(CodeTable codeTable) {
        Map<String, Object> errors = new LinkedHashMap<>();

        List<String> roles = codes("desired_roles", desiredRoles, 1, MAX_ROLES, CodeType.JOB, codeTable, errors);
        List<String> industries = codes("desired_industries", desiredIndustries, 0, MAX_INDUSTRIES,
                CodeType.INDUSTRY, codeTable, errors);
        List<String> regions = codes("desired_regions", desiredRegions, 1, MAX_REGIONS, CodeType.REGION, codeTable, errors);
        List<String> employment = codes("employment_types", employmentTypes, 0, Integer.MAX_VALUE,
                CodeType.JOB_TYPE, codeTable, errors);
        List<String> skillTags = tags("skills", skills, 1, errors);
        List<String> certificateTags = tags("certificates", certificates, 0, errors);

        int career = careerYears == null ? 0 : careerYears;
        if (career < 0 || career > MAX_CAREER_YEARS) {
            errors.put("career_years", "경력 연수는 0~" + MAX_CAREER_YEARS + " 사이로 보내 주세요. (신입은 0)");
        }

        String education = educationLevel == null || educationLevel.isBlank() ? null : educationLevel.trim();
        if (education != null && EducationLevel.fromCode(education).isEmpty()) {
            errors.put("education_level", "최종 학력은 고졸, 초대졸, 대졸, 석사, 박사 중 하나로 보내 주세요.");
        }

        if (!errors.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, errors);
        }
        return new ProfileForm(roles, industries, regions, career, graduationDate, education,
                employment, skillTags, certificateTags);
    }

    /** 코드 칸: 정리 → 개수 → 코드표에 있는지 */
    private static List<String> codes(String field, List<String> values, int min, int max, CodeType type,
                                      CodeTable codeTable, Map<String, Object> errors) {
        List<String> cleaned = clean(field, values, errors);
        if (cleaned == null) {
            return List.of();
        }
        if (!checkCount(field, cleaned.size(), min, max, errors)) {
            return cleaned;
        }
        List<String> unknown = codeTable.unknownCodes(type, cleaned);
        if (!unknown.isEmpty()) {
            errors.put(field, "코드표에 없는 값이 있어요: " + String.join(", ", unknown));
        }
        return cleaned;
    }

    /** 태그 칸: 정리 → 개수 → 길이 → 제어 문자 */
    private static List<String> tags(String field, List<String> values, int min, Map<String, Object> errors) {
        List<String> cleaned = clean(field, values, errors);
        if (cleaned == null) {
            return List.of();
        }
        if (!checkCount(field, cleaned.size(), min, MAX_TAGS, errors)) {
            return cleaned;
        }
        if (cleaned.stream().anyMatch(tag -> tag.codePointCount(0, tag.length()) > MAX_TAG_LENGTH)) {
            errors.put(field, "태그 하나는 " + MAX_TAG_LENGTH + "자까지 넣을 수 있어요.");
        } else if (cleaned.stream().anyMatch(tag -> tag.chars().anyMatch(Character::isISOControl))) {
            // \u0000 은 PostgreSQL 이 저장하지 못해서(500) 막는다. 줄바꿈 · 탭도 한 줄 태그에는 안 맞음 (2-08 제목과 같은 규칙)
            errors.put(field, "태그에 쓸 수 없는 문자가 있어요.");
        }
        return cleaned;
    }

    /** null 배열은 빈 배열. 항목은 앞뒤 공백 정리 · 중복 제거. 빈 항목이 있으면 null 을 돌려주고 에러를 남긴다 */
    private static List<String> clean(String field, List<String> values, Map<String, Object> errors) {
        if (values == null) {
            return new ArrayList<>();
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                errors.put(field, "빈 값은 넣을 수 없어요.");
                return null;
            }
            cleaned.add(value.trim());
        }
        return new ArrayList<>(cleaned);
    }

    private static boolean checkCount(String field, int size, int min, int max, Map<String, Object> errors) {
        if (size < min) {
            errors.put(field, min == 1 ? "1개 이상 골라 주세요." : min + "개 이상 골라 주세요.");
            return false;
        }
        if (size > max) {
            errors.put(field, max + "개까지 고를 수 있어요.");
            return false;
        }
        return true;
    }
}
