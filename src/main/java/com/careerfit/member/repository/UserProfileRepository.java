package com.careerfit.member.repository;

import com.careerfit.member.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 가입 폼 (2-07). 키는 회원 번호 */
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {

    /**
     * 줄이 없을 때만 빈 줄(DB 기본값)을 만든다. 이미 있으면 아무것도 안 함.
     * 같은 회원의 첫 저장이 동시에 와도 PK 에러가 나지 않으므로, 바깥 트랜잭션 안에서 불러도 안전하다.
     */
    @Modifying
    @Query(value = "INSERT INTO user_profiles (user_id) VALUES (:userId) ON CONFLICT (user_id) DO NOTHING",
            nativeQuery = true)
    void insertIfAbsent(@Param("userId") Long userId);
}
