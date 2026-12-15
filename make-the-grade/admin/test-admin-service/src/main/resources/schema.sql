-- Test Database (test-db), owned by Test Administration and read by Admin Sign-in.
CREATE TABLE IF NOT EXISTS administrators (
    userid        VARCHAR(64)  PRIMARY KEY,
    salt          VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(128) NOT NULL
);

-- The deterministic roster. Student Sign-in hardcodes the same roster and reads no database.
CREATE TABLE IF NOT EXISTS roster (
    student_id  VARCHAR(16) PRIMARY KEY,
    school_id   VARCHAR(16) NOT NULL,
    teacher_id  VARCHAR(16) NOT NULL,
    grade_level INT         NOT NULL
);

-- A student test: questions, choices and answer keys as one JSON array in presentation order.
CREATE TABLE IF NOT EXISTS student_tests (
    test_id     VARCHAR(64)  PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    grade_level INT          NOT NULL,
    questions   TEXT         NOT NULL
);

CREATE TABLE IF NOT EXISTS schedule (
    test_id        VARCHAR(64) PRIMARY KEY REFERENCES student_tests (test_id),
    grade_level    INT         NOT NULL,
    scheduled_date DATE        NOT NULL,
    started_at     TIMESTAMPTZ
);
