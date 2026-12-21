# 코드표 (2-07)

가입 폼과 공고 필터가 같이 쓰는 코드표. `GET /codes?type=...` 가 이 파일을 그대로 내려준다.

| 파일 | type | 출처 | 값 |
|---|---|---|---|
| `region.json` | region | 사람인 근무지/지역 코드 (국내 1차 · 2차) | 사람인 숫자 코드. 공고 `location_codes` 와 같음 |
| `job.json` | job | 사람인 직무/직업 코드 (21개 분야 전체) | 사람인 숫자 코드. 공고 `job_codes` 와 같음 |
| `industry.json` | industry | 사람인 산업/업종 코드 | 사람인 숫자 코드. 공고 데이터에는 업종 코드가 없어 아직 매칭에 못 씀 |
| `job_type.json` | job_type | 사람인 근무형태 코드표의 이름 | 공고 데이터가 이름(`정규직`)으로 저장하므로 code = 이름 |
| `education.json` | education | 회원 최종 학력 5단계 (ERD) | 공고 `education_code`(`대졸↑`, `학력무관`)와는 높낮이로 비교 |

- 출처: 사람인 오픈 API 가이드 코드표 (https://oapi.saramin.co.kr/guide/code-table1 ~ 4), 2026-12-21 확인
- 해외 지역 코드는 넣지 않았다 (가입 폼 대상 아님).
- 사람인이 코드를 바꾸면 이 파일을 다시 만든다.
