package com.careerfit.global.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 파라미터에 붙이면 토큰의 회원 번호가 들어온다.
 * 예: public ApiResponse<UserResponse> me(@LoginUser Long userId)
 *
 * 로그인 선택 (공고 탐색처럼 비로그인도 보는 화면):
 * 예: public PageResponse<...> list(@LoginUser(required = false) Long userId)
 * → 토큰이 없으면 401 대신 userId = null 로 통과. 토큰을 보냈는데 틀리거나 만료면 그때는 401.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface LoginUser {

    /** false 면 토큰 없이도 부를 수 있다 (userId = null) */
    boolean required() default true;
}
