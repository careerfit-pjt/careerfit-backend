package com.careerfit.resume.dto;

/** 이력서 줄 한 개 (resume_items). type 은 enum 영어 값 그대로 */
public record ResumeItemResponse(Long id, String type, String content) {
}
