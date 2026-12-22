package com.careerfit.recommend.dto;

/** 좌표를 채우는 단위 (4-02). 단위마다 따로 돌아서, 공고가 많이 밀려 있어도 회원 쪽은 바로 채워진다 */
public enum EmbeddingScope {

    /** 부문 · 요건 (positions, requirements) */
    POSTING,

    /** 이력서 · 이력서 줄 (resumes, resume_items) */
    RESUME,

    /** 가입 폼 (user_profiles.profile_embedding) */
    PROFILE
}
