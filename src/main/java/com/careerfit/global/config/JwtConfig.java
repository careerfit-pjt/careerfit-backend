package com.careerfit.global.config;

import java.time.Clock;

import com.careerfit.global.auth.JwtProperties;
import com.careerfit.global.auth.JwtProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    @Bean
    JwtProvider jwtProvider(JwtProperties properties, Clock clock) {
        return JwtProvider.of(properties, clock);
    }
}
