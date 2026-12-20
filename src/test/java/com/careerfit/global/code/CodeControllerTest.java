package com.careerfit.global.code;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** 실제 코드표 파일로 GET /codes 응답 모양 · 비로그인 호출 · 잘못된 type 확인 */
@WebMvcTest(CodeController.class)
@Import(CodeTable.class)
class CodeControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void 로그인_없이_지역_코드표를_받는다() throws Exception {
        mvc.perform(get("/codes").param("type", "region"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(297))
                .andExpect(jsonPath("$.data[0].code").value("101000"))
                .andExpect(jsonPath("$.data[0].name").value("서울"))
                .andExpect(jsonPath("$.data[0].parent_code").doesNotExist())
                .andExpect(jsonPath("$.data[1].name").value("서울 강남구"))
                .andExpect(jsonPath("$.data[1].parent_code").value("101000"));
    }

    @Test
    void 직무는_분야_코드와_이름이_같이_온다() throws Exception {
        mvc.perform(get("/codes").param("type", "job"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.code == '84')].name").value("백엔드/서버개발"))
                .andExpect(jsonPath("$.data[?(@.code == '84')].group_code").value("2"))
                .andExpect(jsonPath("$.data[?(@.code == '84')].group_name").value("IT개발·데이터"));
    }

    @Test
    void 고용_형태와_학력은_code_name_만_온다() throws Exception {
        mvc.perform(get("/codes").param("type", "job_type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("정규직"))
                .andExpect(jsonPath("$.data[0].group_code").doesNotExist());
        mvc.perform(get("/codes").param("type", "education"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[2].code").value("대졸"));
    }

    @Test
    void type_이_없거나_모르는_값이면_400() throws Exception {
        mvc.perform(get("/codes"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.details.type").exists());
        mvc.perform(get("/codes").param("type", "salary"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.type")
                        .value("type은 job, region, industry, education, job_type 중 하나로 보내 주세요."));
    }
}
