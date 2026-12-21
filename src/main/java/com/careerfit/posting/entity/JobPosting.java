package com.careerfit.posting.entity;

import com.careerfit.posting.dto.CloseType;
import com.careerfit.posting.dto.JobPostingData;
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
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Entity
@Table(name = "job_postings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class JobPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false, unique = true)
    private String externalId;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false)
    private String title;

    private String career;

    private String region;

    private String industryCode;

    private String educationCode;

    private String keywords;

    private String closeType;

    private String rawContent;

    private Integer minYears;

    private Integer maxYears;

    private Instant postedAt;

    private Instant deadline;

    private Instant modifiedAt;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> locationCodes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> jobCodes = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(nullable = false)
    private List<String> jobTypeCodes = new ArrayList<>();

    // 공고 진행여부 (open/closed)
    @Column(nullable = false)
    private String status;

    // 본문 분석 상태 (pending → rule_ok / failed / model_ok / llm_fixed)
    @Column(nullable = false)
    private String parseStatus;

    @Builder
    private JobPosting(Company company, String externalId, String url, String title,
                       String career, Integer minYears, Integer maxYears, String region,
                       List<String> locationCodes, List<String> jobCodes, List<String> jobTypeCodes,
                       String industryCode, String educationCode, String keywords,
                       Instant postedAt, Instant deadline, String closeType,
                       String rawContent, Instant modifiedAt) {
        this.company = company;
        this.externalId = externalId;
        this.url = url;
        this.title = title;
        this.career = career;
        this.minYears = minYears;
        this.maxYears = maxYears;
        this.region = region;
        this.locationCodes = copyOrEmpty(locationCodes);
        this.jobCodes = copyOrEmpty(jobCodes);
        this.jobTypeCodes = copyOrEmpty(jobTypeCodes);
        this.industryCode = industryCode;
        this.educationCode = educationCode;
        this.keywords = keywords;
        this.postedAt = postedAt;
        this.deadline = deadlineOf(closeType, deadline);
        this.closeType = closeType;
        this.rawContent = rawContent;
        this.modifiedAt = modifiedAt;
        this.status = "open";
        this.parseStatus = "pending";
    }

    /** 다시 수집했을 때 사람인에서 공고가 수정됐는지 여부 */
    public boolean isModified(Instant newModifiedAt) {
        return newModifiedAt == null || !Objects.equals(this.modifiedAt, newModifiedAt);
    }

    /** 다시 수집하고 바뀐 내용으로 고침 */
    public void update(JobPostingData data) {
        this.url = data.url();
        this.title = data.title();
        this.career = data.career();
        this.minYears = data.minYears();
        this.maxYears = data.maxYears();
        this.region = data.region();
        this.locationCodes = copyOrEmpty(data.locationCodes());
        this.jobCodes = copyOrEmpty(data.jobCodes());
        this.jobTypeCodes = copyOrEmpty(data.jobTypeCodes());
        this.industryCode = data.industryCode();
        this.educationCode = data.educationCode();
        this.keywords = data.keywords();
        this.postedAt = data.postedAt();
        this.deadline = deadlineOf(data.closeType(), data.deadline());
        this.closeType = data.closeType();
        this.modifiedAt = data.modifiedAt();
    }

    /** 본문 목록이랑은 따로 들어오니까 새 본문 있을때만 바꾸고 본문이 없거나 빈 글자면 기존 본문 유지, 바뀌면 다시 분석 대기 */
    public void updateRawContent(String newRawContent) {
        if (newRawContent == null || newRawContent.isBlank()) {
            return;
        }
        if (!newRawContent.equals(this.rawContent)) {
            this.rawContent = newRawContent;
            this.parseStatus = "pending";
        }
    }

    /** 채용시(2), 상시(3), 수시(4)는 정해진 마감일이 없어서 비운다 (2-03) */
    private static Instant deadlineOf(String closeType, Instant deadline) {
        String code = CloseType.toCode(closeType);
        return code == null || code.equals(CloseType.DEADLINE.code()) ? deadline : null;
    }

    private static List<String> copyOrEmpty(List<String> values) {
        return values == null ? new ArrayList<>() : new ArrayList<>(values);
    }

}
