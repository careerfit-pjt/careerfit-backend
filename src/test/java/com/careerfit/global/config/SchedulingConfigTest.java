package com.careerfit.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 예약 실행은 서버에서만 켜지고, 데이터 가져오기에서는 꺼진다 (2-03) */
class SchedulingConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(SchedulingConfig.class);

    @Test
    void 평소에는_켜진다() {
        runner.run(context -> assertThat(context).hasSingleBean(SchedulingConfig.class));
    }

    @Test
    void 데이터_가져오기에서는_꺼진다() {
        runner.withPropertyValues("spring.profiles.active=import-data")
                .run(context -> assertThat(context).doesNotHaveBean(SchedulingConfig.class));
    }
}
