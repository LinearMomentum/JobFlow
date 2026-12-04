ALTER TABLE question
    ADD COLUMN IF NOT EXISTS image_urls text;

COMMENT ON COLUMN question.image_urls IS
    '题目图片 URL 列表（JSON 数组）；题干和选项通过 {{fig:N}} 引用对应下标';
