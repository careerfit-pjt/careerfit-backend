package com.careerfit.member.service;

import java.util.List;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.WithdrawRequest;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.resume.service.ResumeFileStore;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 회원 탈퇴 (2-04). users 한 줄을 지우면 가입 폼 · 이력서(줄) · 자소서 · 스크랩 · 지원 · 추천 · 분석은 DB 가 cascade 로
 * 같이 지운다 (V2 스키마). 디스크의 이력서 PDF 는 DB 가 못 지워서 커밋된 뒤에 지운다
 */
@Service
@RequiredArgsConstructor
public class WithdrawService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final ResumeFileStore fileStore;

    /**
     * 없는 회원(이미 탈퇴)이면 401, 비밀번호가 틀리면 400 WRONG_CURRENT_PASSWORD (비밀번호 변경과 같은 규칙).
     * 회원 줄을 먼저 잠가서, 그 뒤로는 이력서가 새로 생기지 못하게 한 다음 PDF 를 지울 이력서 번호를 읽는다
     * (이력서 저장은 회원 줄 외래키를 확인하므로 잠금이 풀릴 때까지 기다리다 실패한다)
     */
    @Transactional
    public void withdraw(Long userId, WithdrawRequest request) {
        String passwordHash = users.lockPasswordHash(userId);
        if (passwordHash == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        if (!passwordEncoder.matches(request.password(), passwordHash)) {
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        List<Long> resumeIds = users.findResumeIds(userId);
        users.deleteRow(userId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                resumeIds.forEach(fileStore::delete);
            }
        });
    }
}
