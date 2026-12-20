package com.careerfit.member.repository;

import com.careerfit.member.entity.UserProfile;
import org.springframework.data.jpa.repository.JpaRepository;

/** 가입 폼 (2-07). 키는 회원 번호 */
public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {
}
