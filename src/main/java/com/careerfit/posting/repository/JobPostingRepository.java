package com.careerfit.posting.repository;

import com.careerfit.posting.entity.JobPosting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface JobPostingRepository extends JpaRepository<JobPosting, Long> {

    Optional<JobPosting> findByExternalId(String externalId);

    /** 마감일이 지난 공고 닫기 (2-03). 바뀐 줄 수를 돌려준다 */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE JobPosting p SET p.status = 'closed' WHERE p.status = 'open' AND p.deadline < :now")
    int closeExpired(@Param("now") Instant now);

    /** 마감이 연장됐거나 마감일이 없어진 공고 다시 열기 (2-03) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE JobPosting p SET p.status = 'open' WHERE p.status = 'closed' AND (p.deadline IS NULL OR p.deadline >= :now)")
    int reopenExtended(@Param("now") Instant now);
}
