-- Student Answers Database (answers-db). The Answer Recorder is its only writer; Reporting reads it.
CREATE TABLE IF NOT EXISTS graded_answers (
    id          BIGSERIAL    PRIMARY KEY,
    student_id  VARCHAR(16)  NOT NULL,
    teacher_id  VARCHAR(16)  NOT NULL,
    school_id   VARCHAR(16)  NOT NULL,
    test_id     VARCHAR(64)  NOT NULL,
    question_id VARCHAR(32)  NOT NULL,
    answer      VARCHAR(200) NOT NULL,
    correct     BOOLEAN      NOT NULL,
    recorded_at TIMESTAMPTZ  NOT NULL,
    CONSTRAINT graded_answers_student_test_question_key UNIQUE (student_id, test_id, question_id)
);

CREATE INDEX IF NOT EXISTS graded_answers_recorded_at_idx ON graded_answers (recorded_at);
