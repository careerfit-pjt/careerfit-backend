package com.careerfit.global.config;

import java.util.List;

import com.careerfit.global.auth.AuthInterceptor;
import com.careerfit.global.auth.LoginUserArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 로그인 확인 인터셉터 · CORS 등록.
 * JwtConfig · ClockConfig 를 직접 가져와서 @WebMvcTest 에서도 따로 설정 없이 뜬다.
 */
@Configuration(proxyBeanMethods = false)
@Import({JwtConfig.class, ClockConfig.class})
@EnableConfigurationProperties(CorsProperties.class)
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final LoginUserArgumentResolver loginUserArgumentResolver;
    private final CorsProperties corsProperties;

    /**
     * 화면 서버가 다른 주소(예: localhost:5173)에서 API 를 부를 수 있게 한다.
     * 로그인은 Authorization 헤더(토큰)라서 쿠키는 안 보낸다(allowCredentials 끔).
     * 사전 요청(OPTIONS)은 인터셉터가 로그인 확인 없이 통과시킨다
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(corsProperties.allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE")
                .allowedHeaders(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE)
                .exposedHeaders(HttpHeaders.CONTENT_DISPOSITION)   // 이력서 PDF 보기
                .maxAge(3600);   // 사전 요청 결과를 브라우저가 1시간 기억
    }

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
