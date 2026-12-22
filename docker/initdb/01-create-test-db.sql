-- 테스트 전용 DB. 처음 컨테이너를 만들 때(볼륨이 비었을 때) 한 번만 돈다.
-- 이미 DB 를 쓰던 사람은 README 의 "테스트 DB" 명령을 한 번 실행하면 된다.
-- 표 · pgvector 는 테스트가 처음 돌 때 Flyway 가 만든다.
CREATE DATABASE careerfit_test;
