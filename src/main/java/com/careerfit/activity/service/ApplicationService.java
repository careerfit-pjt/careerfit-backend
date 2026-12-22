package com.careerfit.activity.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import com.careerfit.activity.dto.ApplicationCreateRequest;
import com.careerfit.activity.dto.ApplicationResponse;
import com.careerfit.activity.dto.ApplicationUpdateRequest;
import com.careerfit.activity.entity.Application;
import com.careerfit.activity.repository.ApplicationJdbcRepository;
import com.careerfit.activity.repository.ApplicationRepository;
import com.careerfit.global.auth.OwnerCheck;
import com.careerfit.global.error.BusinessException;
import com.careerfit.global.error.ErrorCode;
import com.careerfit.member.repository.UserRepository;
import com.careerfit.posting.entity.JobPosting;
import com.careerfit.posting.repository.JobPostingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 지원 추가 · 현황 · 달력 · 단계와 일정 변경 · 삭제 (5-03). 자기 것만 */
@Service
@RequiredArgsConstructor
public class ApplicationService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String DEFAULT_STAGE = "planned";

    // 받는 날짜 범위. 오타로 들어온 이상한 연도와 DB 에 못 넣는 값을 막는다
    private static final LocalDate MIN_DATE = LocalDate.of(2000, 1, 1);
    private static final LocalDate MAX_DATE = LocalDate.of(2100, 12, 31);

    private final ApplicationRepository applications;
    private final ApplicationJdbcRepository applicationInserts;
    private final JobPostingRepository jobPostings;
    private final UserRepository users;
    private final Clock clock;

    /** POST /applications. 공고마다 1줄. 마감 전에 지원하고 나중에 적을 수 있어서 마감 공고도 받는다 */
    @Transactional
    public ApplicationResponse create(Long userId, ApplicationCreateRequest request) {
        // 토큰은 맞는데 회원이 없음 (탈퇴 등) → 다시 로그인하도록 401 (MeService 와 같은 규칙)
        if (!users.existsById(userId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        Instant nextEventAt = toEventInstant(request.nextEventAt());
        JobPosting posting = jobPostings.findById(request.jobPostingId())
                .orElseThrow(() -> new BusinessException(ErrorCode.JOB_POSTING_NOT_FOUND));

        String stage = request.stage() == null ? DEFAULT_STAGE : request.stage();
        Instant now = now();
        // 이미 있으면 넣지 않는다. 동시에 여러 번 와도 한 줄만 남고, 나머지는 기존 번호와 함께 409
        Long id = applicationInserts.insertIfAbsent(userId, posting.getId(), stage, nextEventAt, now)
                .orElseThrow(() -> exists(userId, posting.getId()));
        return ApplicationResponse.of(applications.findById(id).orElseThrow(), now);
    }

    /** 기존 줄이 그사이 지워졌으면(아주 드묾) 번호 없이 409 */
    private BusinessException exists(Long userId, Long jobPostingId) {
        return applications.findByUserIdAndJobPostingId(userId, jobPostingId)
                .map(existing -> new BusinessException(ErrorCode.APPLICATION_EXISTS, Map.of("existing_id", existing.getId())))
                .orElseGet(() -> new BusinessException(ErrorCode.APPLICATION_EXISTS));
    }

    /**
     * GET /applications. from · to 가 둘 다 없으면 전체(지원 현황), 하나라도 있으면 그 기간의 일정만(달력).
     * 날짜는 서울 기준이고 to 날짜도 포함한다.
     */
    @Transactional(readOnly = true)
    public List<ApplicationResponse> list(Long userId, LocalDate from, LocalDate to) {
        checkDate("from", from);
        checkDate("to", to);
        List<Application> found;
        if (from == null && to == null) {
            found = applications.findByUserIdOrderByStageUpdatedAtDescIdDesc(userId);
        } else {
            LocalDate start = from == null ? MIN_DATE : from;
            LocalDate end = to == null ? MAX_DATE : to;
            if (start.isAfter(end)) {
                throw invalid("to", "끝나는 날짜는 시작 날짜보다 빠를 수 없어요.");
            }
            found = applications.findCalendar(userId,
                    start.atStartOfDay(SEOUL).toInstant(), end.plusDays(1).atStartOfDay(SEOUL).toInstant());
        }
        Instant now = now();
        return found.stream().map(application -> ApplicationResponse.of(application, now)).toList();
    }

    /** PATCH /applications/{id}. 보낸 칸만 바꾼다 */
    @Transactional
    public ApplicationResponse update(Long userId, Long id, ApplicationUpdateRequest request) {
        Application application = findOwned(userId, id);
        Instant now = now();
        if (request.hasNextEventAt()) {
            application.changeNextEventAt(toEventInstant(request.getNextEventAt()));
        }
        if (request.getStage() != null) {
            application.changeStage(request.getStage(), now);
        }
        return ApplicationResponse.of(application, now);
    }

    /** DELETE /applications/{id} */
    @Transactional
    public void delete(Long userId, Long id) {
        // 읽고 나서 지우면 두 번 동시에 지울 때 500 이 나서, 조건을 건 DELETE 한 번으로 지운다
        if (applications.deleteOwned(id, userId) == 0) {
            findOwned(userId, id);   // 없으면 404, 남의 거면 403
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }

    /** 없으면 404, 남의 거면 403 */
    private Application findOwned(Long userId, Long id) {
        Application application = applications.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        OwnerCheck.validate(application.getUserId(), userId);
        return application;
    }

    private static Instant toEventInstant(OffsetDateTime time) {
        if (time == null) {
            return null;
        }
        // 서울 날짜로 바꾸기 전에 연도부터 본다 (아주 큰 연도는 시간대를 바꾸다 넘칠 수 있음)
        if (time.getYear() < MIN_DATE.getYear() || time.getYear() > MAX_DATE.getYear()) {
            throw invalid("next_event_at", "날짜를 확인해 주세요.");
        }
        checkDate("next_event_at", time.atZoneSameInstant(SEOUL).toLocalDate());
        return time.toInstant().truncatedTo(ChronoUnit.MICROS);
    }

    private static void checkDate(String field, LocalDate date) {
        if (date != null && (date.isBefore(MIN_DATE) || date.isAfter(MAX_DATE))) {
            throw invalid(field, "날짜를 확인해 주세요.");
        }
    }

    private static BusinessException invalid(String field, String message) {
        return new BusinessException(ErrorCode.VALIDATION_ERROR, Map.of(field, message));
    }

    /** DB(TIMESTAMPTZ)는 마이크로초까지만 저장해서 맞춰서 자름 */
    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
