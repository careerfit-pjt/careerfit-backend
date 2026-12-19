-- CareerFit seed 데이터 (0-04)
-- 사람인 API 승인 전, 공고 목록·검색(2-10)·공고 상세(3-06) 등을 개발할 때 쓰는 예시 데이터
-- 내용은 src/main/resources/sample (PR #41, run-1 → run-2 최종 상태)를 따르고
-- 아이디는 SEED- 접두사를 씀 (SAMPLE- 아이디를 쓰는 CompanyServiceTest와 안 겹치게)
--
-- 실행 (로컬 DB):
--   docker exec -i careerfit-db psql -U <DB_USERNAME> -d careerfit -v ON_ERROR_STOP=1 -1 < src/test/resources/db/seed/seed-example.sql
-- 여러 번 실행해도 됨: 맨 앞에서 기존 seed 데이터를 지우고 다시 넣음
-- id는 직접 넣지 않음 (IDENTITY 번호가 꼬이지 않게). 표끼리는 external_id 같은 자연 키로 연결

-- =====================================================================
-- 0. 기존 seed 지우기 (자식 → 부모 순서)
-- =====================================================================
-- 회원을 지우면 가입 폼·이력서·스크랩·지원·추천·분석·자소서가 cascade로 같이 지워짐
DELETE FROM users WHERE email LIKE '%@seed.careerfit.test';
-- 공고를 지우면 부문·요건이 cascade로 같이 지워짐
DELETE FROM job_postings WHERE external_id LIKE 'SEED-%';
-- 기업은 공고가 남아 있으면 restrict로 막히므로 공고 다음에 지움
DELETE FROM companies WHERE saramin_company_id LIKE 'SEED-%';

-- =====================================================================
-- 1. 기업 (companies) 5개
-- =====================================================================
INSERT INTO companies (saramin_company_id, name, industry) VALUES
    ('SEED-C001', '(주)샘플테크',     'IT서비스'),
    ('SEED-C002', '하늘데이터(주)',   '데이터·분석'),
    ('SEED-C003', '(주)오렌지커머스', '이커머스'),
    ('SEED-C004', '바다AI랩',         'AI·소프트웨어'),   -- run-2에서 업종이 채워진 상태
    ('SEED-C005', '(주)가상물류',     '물류·운송');

-- =====================================================================
-- 2. 공고 (job_postings) 9개
-- =====================================================================
-- posted_at: 샘플엔 비어 있지만 최신순 정렬(2-10)을 확인하려고 채움
-- parse_status: 부문·요건까지 정리된 상태로 넣으므로 rule_ok
INSERT INTO job_postings (
    company_id, external_id, url, title, career, min_years, max_years, region,
    location_codes, job_codes, education_code, job_type_codes, keywords,
    posted_at, deadline, close_type, status, raw_content, parse_status, modified_at
)
SELECT c.id, v.external_id, 'https://www.saramin.co.kr/zf_user/jobs/relay/view?rec_idx=' || v.external_id,
       v.title, v.career, v.min_years, v.max_years, v.region,
       v.location_codes, v.job_codes, v.education_code, v.job_type_codes, v.keywords,
       v.posted_at::timestamptz, v.deadline::timestamptz, v.close_type, v.status, v.raw_content, 'rule_ok',
       v.modified_at::timestamptz
FROM (VALUES
    -- 경력 범위 3~5년, run-2에서 제목·마감일 바뀜
    ('SEED-1001', 'SEED-C001', '[샘플테크] 백엔드 개발자 (Java/Spring) - 마감 연장', '경력 3~5년', 3, 5, '서울 구로구',
     ARRAY['101000', '101070'], ARRAY['84', '235', '291'], '대졸↑', ARRAY['정규직'], '백엔드/서버개발, Java, Spring',
     '2026-12-01 09:00:00+09', '2027-01-31 23:59:59+09', '마감일', 'open',
     E'주요업무\n- 주문·결제 API 설계 및 개발\n- PostgreSQL 쿼리 성능 개선\n\n자격요건\n- Java, Spring Boot 실무 3년 이상\n- RDBMS 설계 경험\n\n우대사항\n- JPA 사용 경험\n- 코드 리뷰 문화 경험',
     '2026-12-16 00:00:00+09'),
    -- 신입 (0, 0)
    ('SEED-1002', 'SEED-C001', '[샘플테크] 프론트엔드 신입 개발자', '신입', 0, 0, '서울 구로구',
     ARRAY['101000', '101070'], ARRAY['92', '87'], '초대졸↑', ARRAY['정규직'], '프론트엔드, 웹개발',
     '2026-12-02 09:00:00+09', '2027-01-20 23:59:59+09', '마감일', 'open',
     E'주요업무\n- 사내 관리자 화면 개발\n\n자격요건\n- HTML, CSS, JavaScript 기본기\n- React 학습 경험\n\n우대사항\n- TypeScript 사용 경험',
     '2026-12-11 00:00:00+09'),
    -- 경력 하한만 (max_years NULL), 마감일 없음 (채용시)
    ('SEED-1003', 'SEED-C002', '[하늘데이터] 데이터 엔지니어', '경력3년↑', 3, NULL, '경기 성남시 분당구',
     ARRAY['102000'], ARRAY['84', '272'], '대졸↑', ARRAY['정규직'], '백엔드/서버개발, Python',
     '2026-12-05 09:00:00+09', NULL, '채용시', 'open',
     E'주요업무\n- 데이터 수집 파이프라인 운영\n- 배치 작업 개발\n\n자격요건\n- Python 실무 3년 이상\n- SQL 능숙\n\n우대사항\n- Airflow 경험',
     '2026-12-12 00:00:00+09'),
    -- 신입·경력, 상시채용, 부문 2개
    ('SEED-1004', 'SEED-C003', '[오렌지커머스] 풀스택 개발자', '신입·경력', 0, NULL, '서울 강남구',
     ARRAY['101000', '101010'], ARRAY['84', '92', '87'], '학력무관', ARRAY['정규직'], '백엔드/서버개발, 프론트엔드, 웹개발',
     '2026-12-03 09:00:00+09', NULL, '상시채용', 'open',
     E'주요업무\n- 쇼핑몰 기능 개발 (프론트·백엔드)\n\n자격요건\n- 웹 서비스 개발 경험 (개인 프로젝트 포함)\n\n우대사항\n- Spring 또는 Node.js 경험',
     '2026-12-09 00:00:00+09'),
    -- 경력무관, 지역·직무 코드 여러 개
    ('SEED-1005', 'SEED-C004', '[바다AI랩] AI 서비스 백엔드 개발자', '경력무관', 0, NULL, '서울 강남구, 경기 성남시 분당구',
     ARRAY['101000', '101010', '102000'], ARRAY['181', '84', '272', '142'], '학력무관', ARRAY['정규직'], 'AI(인공지능), 백엔드/서버개발, Python, API',
     '2026-12-08 09:00:00+09', '2027-01-31 23:59:59+09', '마감일', 'open',
     E'주요업무\n- LLM 기반 기능 API 개발\n- 모델 서빙 서버 운영\n\n자격요건\n- Python 웹 프레임워크 사용 경험\n\n우대사항\n- 벡터 DB 사용 경험\n- FastAPI 경험',
     '2026-12-13 00:00:00+09'),
    -- 마감일 지남 → 마감 처리된 상태 (closed)
    ('SEED-1006', 'SEED-C005', '[가상물류] 백엔드 개발자', '경력 1~3년', 1, 3, '부산 해운대구',
     ARRAY['106000'], ARRAY['84', '235'], '대졸↑', ARRAY['정규직'], '백엔드/서버개발, Java',
     '2026-11-20 09:00:00+09', '2026-12-10 23:59:59+09', '마감일', 'closed',
     E'주요업무\n- 배송 추적 시스템 개발\n\n자격요건\n- Java 실무 1년 이상\n\n우대사항\n- 물류 도메인 경험',
     '2026-12-01 00:00:00+09'),
    -- 계약직
    ('SEED-1007', 'SEED-C002', '[하늘데이터] 데이터 분석가 (계약직)', '경력 2~4년', 2, 4, '경기 성남시 분당구',
     ARRAY['102000'], ARRAY['272'], '대졸↑', ARRAY['계약직'], 'Python',
     '2026-12-10 09:00:00+09', '2027-01-05 23:59:59+09', '마감일', 'open',
     E'주요업무\n- 서비스 지표 분석 및 리포트 작성\n\n자격요건\n- SQL, Python 데이터 분석 경험 2년 이상\n\n우대사항\n- 통계 전공',
     '2026-12-14 00:00:00+09'),
    -- 고용형태 여러 개 (정규직, 계약직)
    ('SEED-1008', 'SEED-C003', '[오렌지커머스] 백엔드 개발자 (API)', '경력2년↑', 2, NULL, '서울 강남구',
     ARRAY['101000', '101010'], ARRAY['84', '142', '282'], '학력무관', ARRAY['정규직', '계약직'], '백엔드/서버개발, API, RestAPI',
     '2026-12-12 09:00:00+09', '2027-01-10 23:59:59+09', '마감일', 'open',
     E'주요업무\n- 외부 제휴사 연동 REST API 개발\n\n자격요건\n- REST API 설계 경험 2년 이상\n\n우대사항\n- 대용량 트래픽 경험',
     '2026-12-15 00:00:00+09'),
    -- run-2에서 새로 들어온 공고
    ('SEED-1009', 'SEED-C001', '[샘플테크] DevOps 엔지니어', '경력 2~5년', 2, 5, '서울 구로구',
     ARRAY['101000', '101070'], ARRAY['84'], '대졸↑', ARRAY['정규직'], '백엔드/서버개발',
     '2026-12-16 09:00:00+09', '2027-02-15 23:59:59+09', '마감일', 'open',
     E'주요업무\n- CI/CD 파이프라인 운영\n- 클라우드 인프라 관리\n\n자격요건\n- Linux, Docker 실무 2년 이상\n\n우대사항\n- Kubernetes 경험',
     '2026-12-16 00:00:00+09')
) AS v (external_id, company_key, title, career, min_years, max_years, region,
        location_codes, job_codes, education_code, job_type_codes, keywords,
        posted_at, deadline, close_type, status, raw_content, modified_at)
JOIN companies c ON c.saramin_company_id = v.company_key;

-- =====================================================================
-- 3. 모집 부문 (positions) 11개
-- =====================================================================
-- 공고 하나에 부문 1개가 기본, 1004는 부문 2개 (부문이 여러 개인 공고)
-- 1008의 '모바일 앱 개발'은 재수집 때 공고에서 빠진 부문 → is_active = false (상세 화면에 안 보여야 함)
INSERT INTO positions (job_posting_id, name, location, is_active)
SELECT jp.id, v.name, v.location, v.is_active
FROM (VALUES
    ('SEED-1001', '백엔드 개발',     '서울 구로구',        TRUE),
    ('SEED-1002', '프론트엔드 개발', '서울 구로구',        TRUE),
    ('SEED-1003', '데이터 엔지니어', '경기 성남시 분당구', TRUE),
    ('SEED-1004', '프론트엔드 개발', '서울 강남구',        TRUE),
    ('SEED-1004', '백엔드 개발',     '서울 강남구',        TRUE),
    ('SEED-1005', 'AI 서비스 백엔드', '서울 강남구',       TRUE),
    ('SEED-1006', '백엔드 개발',     '부산 해운대구',      TRUE),
    ('SEED-1007', '데이터 분석',     '경기 성남시 분당구', TRUE),
    ('SEED-1008', '백엔드 개발',     '서울 강남구',        TRUE),
    ('SEED-1008', '모바일 앱 개발',  '서울 강남구',        FALSE),
    ('SEED-1009', 'DevOps',          '서울 구로구',        TRUE)
) AS v (external_id, name, location, is_active)
JOIN job_postings jp ON jp.external_id = v.external_id;

-- =====================================================================
-- 4. 요건 (requirements)
-- =====================================================================
-- raw_content의 주요업무 → duty, 자격요건 → required, 우대사항 → preferred
-- 1001의 'Kotlin 사용 경험'은 재수집 때 빠진 요건 → is_active = false
INSERT INTO requirements (position_id, type, content, is_active)
SELECT p.id, v.type, v.content, v.is_active
FROM (VALUES
    ('SEED-1001', '백엔드 개발', 'duty',      '주문·결제 API 설계 및 개발',           TRUE),
    ('SEED-1001', '백엔드 개발', 'duty',      'PostgreSQL 쿼리 성능 개선',            TRUE),
    ('SEED-1001', '백엔드 개발', 'required',  'Java, Spring Boot 실무 3년 이상',      TRUE),
    ('SEED-1001', '백엔드 개발', 'required',  'RDBMS 설계 경험',                      TRUE),
    ('SEED-1001', '백엔드 개발', 'preferred', 'JPA 사용 경험',                        TRUE),
    ('SEED-1001', '백엔드 개발', 'preferred', '코드 리뷰 문화 경험',                  TRUE),
    ('SEED-1001', '백엔드 개발', 'preferred', 'Kotlin 사용 경험',                     FALSE),

    ('SEED-1002', '프론트엔드 개발', 'duty',      '사내 관리자 화면 개발',            TRUE),
    ('SEED-1002', '프론트엔드 개발', 'required',  'HTML, CSS, JavaScript 기본기',     TRUE),
    ('SEED-1002', '프론트엔드 개발', 'required',  'React 학습 경험',                  TRUE),
    ('SEED-1002', '프론트엔드 개발', 'preferred', 'TypeScript 사용 경험',             TRUE),

    ('SEED-1003', '데이터 엔지니어', 'duty',      '데이터 수집 파이프라인 운영',      TRUE),
    ('SEED-1003', '데이터 엔지니어', 'duty',      '배치 작업 개발',                   TRUE),
    ('SEED-1003', '데이터 엔지니어', 'required',  'Python 실무 3년 이상',             TRUE),
    ('SEED-1003', '데이터 엔지니어', 'required',  'SQL 능숙',                         TRUE),
    ('SEED-1003', '데이터 엔지니어', 'preferred', 'Airflow 경험',                     TRUE),

    ('SEED-1004', '프론트엔드 개발', 'duty',      '쇼핑몰 화면 개발',                 TRUE),
    ('SEED-1004', '프론트엔드 개발', 'required',  '웹 서비스 개발 경험 (개인 프로젝트 포함)', TRUE),
    ('SEED-1004', '백엔드 개발',     'duty',      '쇼핑몰 서버 기능 개발',            TRUE),
    ('SEED-1004', '백엔드 개발',     'required',  '웹 서비스 개발 경험 (개인 프로젝트 포함)', TRUE),
    ('SEED-1004', '백엔드 개발',     'preferred', 'Spring 또는 Node.js 경험',         TRUE),

    ('SEED-1005', 'AI 서비스 백엔드', 'duty',      'LLM 기반 기능 API 개발',          TRUE),
    ('SEED-1005', 'AI 서비스 백엔드', 'duty',      '모델 서빙 서버 운영',             TRUE),
    ('SEED-1005', 'AI 서비스 백엔드', 'required',  'Python 웹 프레임워크 사용 경험',  TRUE),
    ('SEED-1005', 'AI 서비스 백엔드', 'preferred', '벡터 DB 사용 경험',               TRUE),
    ('SEED-1005', 'AI 서비스 백엔드', 'preferred', 'FastAPI 경험',                    TRUE),

    ('SEED-1006', '백엔드 개발', 'duty',      '배송 추적 시스템 개발',                TRUE),
    ('SEED-1006', '백엔드 개발', 'required',  'Java 실무 1년 이상',                   TRUE),
    ('SEED-1006', '백엔드 개발', 'preferred', '물류 도메인 경험',                     TRUE),

    ('SEED-1007', '데이터 분석', 'duty',      '서비스 지표 분석 및 리포트 작성',      TRUE),
    ('SEED-1007', '데이터 분석', 'required',  'SQL, Python 데이터 분석 경험 2년 이상', TRUE),
    ('SEED-1007', '데이터 분석', 'preferred', '통계 전공',                            TRUE),

    ('SEED-1008', '백엔드 개발',    'duty',      '외부 제휴사 연동 REST API 개발',    TRUE),
    ('SEED-1008', '백엔드 개발',    'required',  'REST API 설계 경험 2년 이상',       TRUE),
    ('SEED-1008', '백엔드 개발',    'preferred', '대용량 트래픽 경험',                TRUE),
    ('SEED-1008', '모바일 앱 개발', 'required',  'Android 또는 iOS 개발 경험',        FALSE),

    ('SEED-1009', 'DevOps', 'duty',      'CI/CD 파이프라인 운영',                     TRUE),
    ('SEED-1009', 'DevOps', 'duty',      '클라우드 인프라 관리',                      TRUE),
    ('SEED-1009', 'DevOps', 'required',  'Linux, Docker 실무 2년 이상',               TRUE),
    ('SEED-1009', 'DevOps', 'preferred', 'Kubernetes 경험',                           TRUE)
) AS v (external_id, position_name, type, content, is_active)
JOIN job_postings jp ON jp.external_id = v.external_id
JOIN positions p ON p.job_posting_id = jp.id AND p.name = v.position_name;
