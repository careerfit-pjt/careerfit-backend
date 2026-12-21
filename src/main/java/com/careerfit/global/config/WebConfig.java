package com.careerfit.global.config;

import java.util.List;

import com.careerfit.global.auth.AuthInterceptor;
import com.careerfit.global.auth.LoginUserArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로그인 확인 인터셉터 등록.
 * JwtConfig · ClockConfig 를 직접 가져와서 @WebMvcTest 에서도 따로 설정 없이 뜬다.
 */
@Configuration(proxyBeanMethods = false)
@Import({JwtConfig.class, ClockConfig.class})
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final LoginUserArgumentResolver loginUserArgumentResolver;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/auth/signup",
                        "/auth/login",
                        "/health",
                        "/error",
                        "/codes"     // 코드표: 가입 폼 · 비로그인 공고 필터도 씀 (2-07)
                );
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(loginUserArgumentResolver);
    }
}
