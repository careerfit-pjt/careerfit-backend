-- 이력서를 OCR 로 읽었는지 (3-04 스캔 이력서). 스캔본 PDF 는 AI 서버가 OCR 로 글자를 읽어서 틀린 글자가 있을 수 있다.
-- true 면 화면이 업로드 직후 · 상세에서 "OCR 로 읽어서 틀린 글자가 있을 수 있어요. 확인해 주세요"를 띄운다.
-- 있던 이력서와 회원이 직접 고친 새 버전(3-05)은 false.
ALTER TABLE resumes ADD COLUMN ocr BOOLEAN NOT NULL DEFAULT FALSE;
