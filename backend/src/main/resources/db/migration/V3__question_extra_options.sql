ALTER TABLE question
    ADD COLUMN IF NOT EXISTS option_e text,
    ADD COLUMN IF NOT EXISTS option_f text,
    ADD COLUMN IF NOT EXISTS option_g text,
    ADD COLUMN IF NOT EXISTS option_h text,
    ADD COLUMN IF NOT EXISTS option_i text,
    ADD COLUMN IF NOT EXISTS option_j text;

ALTER TABLE question
    DROP CONSTRAINT IF EXISTS ck_question_answer;

ALTER TABLE question
    ADD CONSTRAINT ck_question_answer
    CHECK (answer IN ('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J'));

COMMENT ON COLUMN question.option_e IS '选项 E（科目B 可能有 5〜10 个选项）';
COMMENT ON COLUMN question.option_f IS '选项 F';
COMMENT ON COLUMN question.option_g IS '选项 G';
COMMENT ON COLUMN question.option_h IS '选项 H';
COMMENT ON COLUMN question.option_i IS '选项 I';
COMMENT ON COLUMN question.option_j IS '选项 J';
