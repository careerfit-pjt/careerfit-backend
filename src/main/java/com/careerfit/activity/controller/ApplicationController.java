package com.careerfit.activity.controller;

import java.time.LocalDate;
import java.util.List;

import com.careerfit.activity.dto.ApplicationCreateRequest;
import com.careerfit.activity.dto.ApplicationResponse;
import com.careerfit.activity.dto.ApplicationUpdateRequest;
import com.careerfit.activity.service.ApplicationService;
import com.careerfit.global.auth.LoginUser;
import com.careerfit.global.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 지원 현황 (5-03) */
@RestController
@RequestMapping("/applications")
@RequiredArgsConstructor
public class ApplicationController {

    private final ApplicationService applicationService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ApplicationResponse> create(@LoginUser Long userId,
                                                   @Valid @RequestBody ApplicationCreateRequest request) {
        return ApiResponse.of(applicationService.create(userId, request));
    }

    /** 날짜 없이 부르면 전체, ?from=2026-12-01&to=2026-12-31 이면 그 기간의 일정만 */
    @GetMapping
    public ApiResponse<List<ApplicationResponse>> list(
            @LoginUser Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.of(applicationService.list(userId, from, to));
    }

    @PatchMapping("/{id}")
    public ApiResponse<ApplicationResponse> update(@LoginUser Long userId, @PathVariable Long id,
                                                   @Valid @RequestBody ApplicationUpdateRequest request) {
        return ApiResponse.of(applicationService.update(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@LoginUser Long userId, @PathVariable Long id) {
        applicationService.delete(userId, id);
    }
}
