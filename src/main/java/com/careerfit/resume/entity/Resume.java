package com.careerfit.resume.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

/**
 * resumes 표 한 줄 = 이력서 한 개 (2-08).
 * embedding 은 여기서 매핑하지 않고 SQL 로 다룬다 (4-02 EmbeddingRepository). 수정은 제자리에서 고치지 않고 새 줄로 저장한다 (3-05).
 */
@Entity
@Table(name = "resumes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Resume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false)
    private String title;

    @Column(name = "file_url")
    private String fileUrl;

    /** OCR 로 읽은 이력서인지 (V5). 직접 고친 새 버전(3-05)은 false */
    @Column(nullable = false, updatable = false)
    private boolean ocr;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    public Resume(Long userId, String title) {
        this(userId, title, false);
    }

    public Resume(Long userId, String title, boolean ocr) {
        this.userId = userId;
        this.title = title;
        this.ocr = ocr;
    }

    /** 파일 이름에 이력서 번호를 쓰므로, 줄을 먼저 저장해 번호를 받은 뒤 붙인다 */
    public void attachFile(String fileUrl) {
        this.fileUrl = fileUrl;
    }
}
