package com.careerfit.recommend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 무엇을 좌표로 바꾸는지 (4-02) */
class EmbeddingTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            가짜대학교 컴퓨터공학과 졸업 2020.03 ~ 2026.02     | 가짜대학교 컴퓨터공학과 졸업
            2020.04 ~ 현재 (주)가짜식품 대리 월 결산            | (주)가짜식품 대리 월 결산
            가짜대학교 재학 2022.03 ~                          | 가짜대학교 재학
            SQLD (2024.12)                                     | SQLD
            2018.06.20 전산세무 2급                            | 전산세무 2급
            TOEIC 720 2016.12.11                               | TOEIC 720
            일정 공유 웹 앱 2022.03 – 2022.08                  | 일정 공유 웹 앱
            Backend Engineer, Fake Pay 2022.03 - Present       | Backend Engineer, Fake Pay
            데이터 인턴 2023년 3월 ~ 2023년 8월                | 데이터 인턴
            데이터 인턴 2023년 3월 2일 ~ 2023년 8월 31일       | 데이터 인턴
            봉사 동아리 2018 ~ 2022                            | 봉사 동아리
            온라인 학습 연구 (2018)                            | 온라인 학습 연구
            외주 개발(2023-01-02 ~ 2023-05-06) 진행            | 외주 개발 진행
            """)
    void 이력서_줄에서_날짜를_뺀다(String line, String expected) {
        assertThat(EmbeddingText.resumeLine(line)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Visual Studio 2019 사용
            학점 3.7/4.5
            매출 2000만원 달성
            2024 공모전 대상
            거래처 2020곳 관리
            Java 17, Spring Boot 3.2
            경력 3년 2개월
            """)
    void 날짜가_아닌_숫자는_그대로_둔다(String line) {
        assertThat(EmbeddingText.resumeLine(line)).isEqualTo(line);
    }

    @Test
    void 날짜만_있는_줄은_그대로_쓴다() {
        assertThat(EmbeddingText.resumeLine("2020.03 ~ 2026.02")).isEqualTo("2020.03 ~ 2026.02");
    }

    @Test
    void 이력서는_날짜를_뺀_줄을_순서대로_잇는다() {
        assertThat(EmbeddingText.resume(List.of("Java", "정보처리기사 (2024.09)", "Java"))).isEqualTo("Java\n정보처리기사");
    }

    @Test
    void 부문은_제목_이름_키워드이고_같은_글자는_한_번만() {
        assertThat(EmbeddingText.position("개발자 채용", "백엔드", "Java, Spring"))
                .isEqualTo("개발자 채용\n백엔드\nJava, Spring");
        assertThat(EmbeddingText.position("백엔드 채용", "백엔드 채용", null)).isEqualTo("백엔드 채용");
    }

    @Test
    void 가입_폼은_비운_칸을_뺀다() {
        assertThat(EmbeddingText.profile(List.of("백엔드/서버개발", "웹개발"), List.of("Java"), List.of(), List.of("게임")))
                .isEqualTo("백엔드/서버개발, 웹개발\nJava\n게임");
    }

    @Test
    void AI_서버_한도보다_길면_앞부분만_쓰고_글자를_반으로_자르지_않는다() {
        assertThat(EmbeddingText.limit("가".repeat(9_000))).hasSize(8_000);

        String cut = EmbeddingText.limit("가".repeat(7_999) + "😀😀");
        assertThat(cut).isEqualTo("가".repeat(7_999));
    }
}
