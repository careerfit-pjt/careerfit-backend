package com.careerfit.global.config;

import java.util.List;

import com.careerfit.global.auth.AuthInterceptor;
import com.careerfit.global.auth.LoginUserArgumentResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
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
     * MVC 설정(addCorsMappings)이 아니라 맨 앞 필터로 둔다. 업로드 크기 초과(413)처럼 컨트롤러를 찾기 전에 나는
     * 에러에도 허용 헤더가 붙어야 화면이 브라우저에 막히지 않고 에러 내용("PDF는 10MB까지")을 읽을 수 있어서.
     * 로그인은 Authorization 헤더(토큰)라서 쿠키는 안 보낸다(allowCredentials 끔).
     * 사전 요청(OPTIONS)은 이 필터가 바로 답해서 로그인 확인까지 가지 않는다
     */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        config.setExposedHeaders(List.of(HttpHeaders.CONTENT_DISPOSITION));   // 이력서 PDF 보기
        config.setMaxAge(3600L);   // 사전 요청 결과를 브라우저가 1시간 기억

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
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
