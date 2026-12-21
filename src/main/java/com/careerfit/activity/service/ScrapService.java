package com.careerfit.activity.service;

import java.time.Clock;
import java.util.List;

import com.careerfit.activity.dto.ScrapResponse;
import com.careerfit.activity.repository.ScrapRepository;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 스크랩 담기 · 취소 · 목록 (5-07). 회원 본인 것만 다루므로 남의 스크랩에 닿을 길이 없다 */
@Service
@RequiredArgsConstructor
public class ScrapService {

    private final ScrapRepository scraps;
    private final UserRepository users;
    private final JobPostingRepository jobPostings;
    private final Clock clock;

    /**
     * PUT /scraps/{job_posting_id}. 이미 담겨 있어도 성공 (멱등).
     * 마감된 공고도 담을 수 있다 (목록에서 회색 카드로 보임).
     */
    @Transactional
    public void add(Long userId, Long jobPostingId) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401 (MeService 와 같은 규칙)
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (!jobPostings.existsById(jobPostingId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        scraps.add(userId, jobPostingId);
    }

    /** DELETE /scraps/{job_posting_id}. 원래 없었어도 성공 (없는 공고 번호여도 204) */
    @Transactional
    public void remove(Long userId, Long jobPostingId) {
        scraps.remove(userId, jobPostingId);
    }

    /** GET /scraps. 최근에 담은 순, 마감 공고 포함 */
    @Transactional(readOnly = true)
    public List<ScrapResponse> list(Long userId) {
        return scraps.findAllByUserId(userId, clock.instant());
    }
}
