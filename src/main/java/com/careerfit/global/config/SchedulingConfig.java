package com.careerfit.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @Scheduled 를 켠다 (2-03 마감 처리).
 * 데이터 가져오기(import-data)는 한 번 하고 끝나야 해서 뺀다. 켜 두면 예약 스레드가 남아 프로그램이 안 꺼진다.
 */
@Configuration
@EnableScheduling
@Profile("!import-data")
public class SchedulingConfig {
}
