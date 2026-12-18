package com.careerfit.member.repository;

import java.util.Optional;

import com.careerfit.member.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmailIgnoreCase(String email);

    /** 가입할 때 이메일을 소문자로 저장하므로 소문자로 찾는다 */
    Optional<User> findByEmail(String email);

    /** API 명세 User.has_profile: user_profiles 줄이 있는지 (가입 폼을 끝냈는지) */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM user_profiles WHERE user_id = :userId)", nativeQuery = true)
    boolean hasProfile(@Param("userId") Long userId);
}
