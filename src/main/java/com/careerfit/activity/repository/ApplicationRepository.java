package com.careerfit.activity.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.careerfit.activity.entity.Application;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    /** 이 공고의 내 지원 기록 (UNIQUE 라서 0개 아니면 1개) */
    Optional<Application> findByUserIdAndJobPostingId(Long userId, Long jobPostingId);

    /** 지원 현황 보드: 내 지원 전체, 최근에 단계가 바뀐 순 */
    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company"})
    List<Application> findByUserIdOrderByStageUpdatedAtDescIdDesc(Long userId);

    /** 달력: 다음 일정이 from 이상 to 미만인 것, 빠른 일정 순. 일정이 없는 것은 안 나온다 */
    @EntityGraph(attributePaths = {"jobPosting", "jobPosting.company"})
    @Query("""
            SELECT a FROM Application a
            WHERE a.userId = :userId AND a.nextEventAt >= :from AND a.nextEventAt < :to
            ORDER BY a.nextEventAt, a.id
            """)
    List<Application> findCalendar(Long userId, Instant from, Instant to);

    /** 내 것이면 지운다. 지운 줄 수 (0 이면 없거나 남의 것) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Application a WHERE a.id = :id AND a.userId = :userId")
    int deleteOwned(Long id, Long userId);
}
