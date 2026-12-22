-- 이력서로 확인할 수 있는 요건인지 (6-03). 성격 · 근무 조건처럼 이력서로 알 수 없으면 FALSE 이고 점수에서 뺀다.
-- 저장해 두어야 판정 줄만 보고도 점수를 다시 계산할 수 있다.
ALTER TABLE analysis_items ADD COLUMN checkable BOOLEAN NOT NULL DEFAULT TRUE;
