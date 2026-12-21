package com.careerfit.member.service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.SignupRequest;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SignupService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponse signup(SignupRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    Map.of("password", "비밀번호가 너무 길어요 (영문 72자, 한글 24자까지)"));
        }

        String email = request.email().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw new BusinessException(ErrorCode.EMAIL_TAKEN);
        }

        String passwordHash = passwordEncoder.encode(request.password());
        User user;
        try {
            user = users.saveAndFlush(new User(email, request.name(), passwordHash));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violation
                    && "uq_users_email".equals(violation.getConstraintName())) {
                throw new BusinessException(ErrorCode.EMAIL_TAKEN);
            }
            throw e;
        }

        return UserResponse.of(user, false);
    }
}
