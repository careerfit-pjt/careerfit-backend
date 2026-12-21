package com.careerfit.coverletter.repository;

import com.careerfit.coverletter.entity.CoverLetter;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CoverLetterRepository extends JpaRepository<CoverLetter, Long> {

    /** 이 공고에 쓴 내 자소서 (UNIQUE라서 0개 아니면 1개) */
    Optional<CoverLetter> findByUserIdAndJobPostingId(Long userId, Long jobPostingId);

    /** 내 자소서 전체 */
    @EntityGraph(attributePaths = "jobPosting")
    List<CoverLetter> findByUserIdOrderByUpdatedAtDesc(Long userId);

    /** 내 공통 자소서(공고 없는 거) */
    List<CoverLetter> findByUserIdAndJobPostingIsNullOrderByUpdatedAtDesc(Long userId);
}
