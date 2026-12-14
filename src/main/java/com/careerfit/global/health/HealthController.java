package com.careerfit.global.health;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.careerfit.global.response.ApiResponse;

/**
 * 헬스체크: 서버가 켜져 있고 DB 조회까지 되는지 확인 (엑셀 0-05 완료 조건)
 * GET /api/health → {"data": {"status": "UP", "db": "UP"}}
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbcTemplate;

    public HealthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, String>>> health() {
        boolean dbUp = isDbUp();
        Map<String, String> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("db", dbUp ? "UP" : "DOWN");
        HttpStatus status = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(ApiResponse.of(result));
    }

    private boolean isDbUp() {
        try {
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return one != null && one == 1;
        } catch (Exception e) {
            return false;
        }
    }
}
