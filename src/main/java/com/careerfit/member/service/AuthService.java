package com.careerfit.member.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;

import com.careerfit.global.auth.JwtProvider;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.dto.LoginRequest;
import com.careerfit.member.dto.LoginResponse;
import com.careerfit.member.dto.UserResponse;
import com.careerfit.member.entity.User;
import com.careerfit.member.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int BCRYPT_MAX_PASSWORD_BYTES = 72;
    /**
     * 없는 이메일일 때도 bcrypt 비교를 한 번 해서, 응답 시간으로 가입 여부가 새지 않게 한다.
     * 아무 문자열이나 bcrypt(cost 10)로 미리 만들어 둔 해시. PasswordConfig 의 cost 를 바꾸면 같이 바꾼다.
     */
    private static final String DUMMY_HASH = "$2a$10$etbO6xXCqLkAeQv3./TebecgWRDBeID814m4.3vKor.BJc5gfxdsq";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final Clock clock;

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        Optional<User> found = users.findByEmail(email);

        // 72바이트가 넘는 비밀번호는 가입 때 막았으므로 맞을 수 없다 (bcrypt가 예외를 던지지 않게 먼저 거른다)
        String password = request.password();
        boolean tooLong = password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_PASSWORD_BYTES;
        String hash = found.map(User::getPasswordHash).orElse(DUMMY_HASH);
        boolean matches = !tooLong && passwordEncoder.matches(password, hash);

        if (found.isEmpty() || !matches) {
            // 이메일이 없을 때와 비밀번호가 틀렸을 때 같은 401 (API 명세)
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        User user = found.get();
        // last_login_at 갱신 (트랜잭션 끝날 때 UPDATE). DB(timestamptz)에 맞춰 마이크로초까지만
        user.recordLogin(clock.instant().truncatedTo(ChronoUnit.MICROS));
        String token = jwtProvider.issue(user.getId());
        return LoginResponse.bearer(token, jwtProvider.getExpiresIn(),
                UserResponse.of(user, users.hasProfile(user.getId())));
    }
}
