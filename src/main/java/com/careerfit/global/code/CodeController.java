package com.careerfit.global.code;

import java.util.List;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /codes?type=job|region|industry|education|job_type (2-07).
 * 가입 폼과 공고 필터가 같은 코드표를 쓰도록 서버 한 곳에서 내려준다. 로그인 없이 부를 수 있다 (WebConfig 에서 제외).
 */
@RestController
@RequiredArgsConstructor
public class CodeController {

    private final CodeTable codeTable;

    @GetMapping("/codes")
    public ApiResponse<List<CodeItem>> list(@RequestParam(required = false) String type) {
        CodeType codeType = CodeType.from(type).orElseThrow(() -> new BusinessException(
                ErrorCode.VALIDATION_ERROR,
                Map.of("type", "type은 " + CodeType.allValues() + " 중 하나로 보내 주세요.")));
        return ApiResponse.of(codeTable.list(codeType));
    }
}
