package com.careerfit.activity.entity;

import java.time.Instant;

import com.careerfit.posting.entity.JobPosting;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/**
 * 지원 기록 (5-03). 회원 · 공고마다 1줄.
 * DynamicUpdate: 바뀐 칸만 저장한다. 단계와 일정을 동시에 따로 고쳐도 서로 덮어쓰지 않게.
 */
@Entity
@Table(name = "applications")
@DynamicUpdate
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_posting_id", nullable = false)
    private JobPosting jobPosting;

    /** planned · document · test · interview · passed · failed */
    @Column(nullable = false)
    private String stage;

    /** 단계가 마지막으로 바뀐 시각. 결과 확인 표시의 기준 */
    @Column(nullable = false)
    private Instant stageUpdatedAt;

    /** 다음 일정 (면접 · 시험 등). 없으면 null */
    private Instant nextEventAt;

    public Application(Long userId, JobPosting jobPosting, String stage, Instant nextEventAt, Instant now) {
        this.userId = userId;
        this.jobPosting = jobPosting;
        this.stage = stage;
        this.nextEventAt = nextEventAt;
        this.stageUpdatedAt = now;
    }

    /** 단계가 실제로 바뀔 때만 시각을 새로 적는다. 같은 단계를 다시 보내면 그대로 */
    public void changeStage(String newStage, Instant now) {
        if (!stage.equals(newStage)) {
            this.stage = newStage;
            this.stageUpdatedAt = now;
        }
    }

    /** null 이면 일정 지우기 */
    public void changeNextEventAt(Instant nextEventAt) {
        this.nextEventAt = nextEventAt;
    }
}
