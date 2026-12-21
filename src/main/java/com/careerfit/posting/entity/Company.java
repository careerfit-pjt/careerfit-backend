package com.careerfit.posting.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String saraminCompanyId;

    @Column(nullable = false)
    private String name;

    private String industry;

    @Builder
    private Company(String saraminCompanyId, String name, String industry) {
        this.saraminCompanyId = saraminCompanyId;
        this.name = name;
        this.industry = industry;
    }

    // 다시 수집했을 때 기존에 있는 회사 정보 업데이트, 값 없으면 기존 값 유지
    public void updateInfo(String name, String industry) {
        if (name != null) {
            this.name = name;
        }
        if (industry != null) {
            this.industry = industry;
        }
    }
}
