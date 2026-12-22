package com.careerfit.coverletter.entity;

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

import java.time.Instant;

@Entity
@Table(name = "cover_letters")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoverLetter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_posting_id")
    private JobPosting jobPosting;

    /** 첨삭 기준 부문. 첨삭 때 서버가 고르고 FeedbackSourceRepository 가 저장한다 (6-05) */
    private Long positionId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    private Instant feedbackAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public CoverLetter(Long userId, JobPosting jobPosting, String title, String content, Instant now) {
        this.userId = userId;
        this.jobPosting = jobPosting;
        this.title = title;
        this.content = content;
        this.updatedAt = now;
    }

    /** 제목, 본문 수정. 공고 연결은 못 바꿈 */
    public void edit(String title, String content, Instant now) {
        this.title = title;
        this.content = content;
        this.updatedAt = now;
    }

}
