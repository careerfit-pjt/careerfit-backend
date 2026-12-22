# careerfit-backend

## 로컬 DB

```bash
cp .env.example .env      # DB 계정 · 비밀번호 · JWT_SECRET 채우기
docker compose up -d      # PostgreSQL 16 + pgvector
./gradlew bootRun
```

DB 는 2개예요.

| DB | 쓰는 곳 |
|---|---|
| `careerfit` | 서버(bootRun). 수집 데이터 · 시연 계정 |
| `careerfit_test` | `./gradlew test` 전용. 테스트가 줄을 만들고 지우므로 개발 데이터와 나눠 둠 |

### 테스트 DB

컨테이너를 처음 만들 때는 `docker/initdb` 가 `careerfit_test` 를 저절로 만들어요.
그 전부터 DB 를 쓰던 경우에는 한 번만 실행해 주세요(데이터는 그대로예요).

```bash
docker exec careerfit-db sh -c 'createdb -U "$POSTGRES_USER" careerfit_test'
```

표는 테스트가 처음 돌 때 Flyway 가 만들어요. 다른 주소를 쓰려면 `.env` 에 `TEST_DB_URL` 을 넣어요.

