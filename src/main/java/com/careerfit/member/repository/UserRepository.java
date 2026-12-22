package com.careerfit.member.repository;

import java.util.List;
import java.util.Optional;

import com.careerfit.member.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmailIgnoreCase(String email);

    /** 가입할 때 이메일을 소문자로 저장하므로 소문자로 찾는다 */
    Optional<User> findByEmail(String email);

    /** API 명세 User.has_profile: user_profiles 줄이 있는지 (가입 폼을 끝냈는지) */
    @Query(value = "SELECT EXISTS (SELECT 1 FROM user_profiles WHERE user_id = :userId)", nativeQuery = true)
    boolean hasProfile(@Param("userId") Long userId);

    /**
     * 대표 이력서 지정 (2-09). 이 회원의 이력서일 때만 바꾸고, 바꾼 줄 수를 돌려준다 (0 = 그새 지워진 이력서).
     * users.primary_resume_id 한 칸을 덮어쓰므로 대표는 항상 최대 1개.
     */
    @Modifying
    @Query(value = """
            UPDATE users u SET primary_resume_id = r.id
            FROM resumes r
            WHERE u.id = :userId AND r.id = :resumeId AND r.user_id = :userId
            """, nativeQuery = true)
    int setPrimaryResume(@Param("userId") Long userId, @Param("resumeId") Long resumeId);

    /**
     * 대표가 비어 있을 때만 이 이력서를 대표로 (2-09, 업로드할 때). 바꿨으면 1.
     * 조건을 UPDATE 한 문장에 넣어서, 동시에 두 개를 올려도 둘 다 대표가 되지 않는다.
     */
    @Modifying
    @Query(value = """
            UPDATE users SET primary_resume_id = :resumeId
            WHERE id = :userId AND primary_resume_id IS NULL
            """, nativeQuery = true)
    int setPrimaryResumeIfEmpty(@Param("userId") Long userId, @Param("resumeId") Long resumeId);

    /** 지금 대표 이력서 번호. 대표가 없으면 null (3-05 suggest_primary) */
    @Query(value = "SELECT primary_resume_id FROM users WHERE id = :userId", nativeQuery = true)
    Long findPrimaryResumeId(@Param("userId") Long userId);

    /** 회원 탈퇴 (2-04): 회원 줄을 잠그고 비밀번호 해시를 읽는다. 없는 회원이면 null */
    @Query(value = "SELECT password_hash FROM users WHERE id = :userId FOR UPDATE", nativeQuery = true)
    String lockPasswordHash(@Param("userId") Long userId);

    /** 회원 탈퇴 (2-04): 지울 이력서 PDF 를 찾으려고 */
    @Query(value = "SELECT id FROM resumes WHERE user_id = :userId", nativeQuery = true)
    List<Long> findResumeIds(@Param("userId") Long userId);

    /** 회원 탈퇴 (2-04): 나머지는 DB 가 cascade 로 지운다 */
    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM users WHERE id = :userId", nativeQuery = true)
    int deleteRow(@Param("userId") Long userId);
}
