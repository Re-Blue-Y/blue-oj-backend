CREATE TABLE question (
    id BIGINT PRIMARY KEY,
    title VARCHAR(255),
    content VARCHAR(255),
    difficulty INT,
    status INT NOT NULL,
    source VARCHAR(255),
    timeLimitMs INT,
    memoryLimitMb INT,
    stackLimitMb INT,
    outputLimitKb INT,
    caseVersion INT NOT NULL,
    submitNum BIGINT NOT NULL DEFAULT 0,
    acceptedNum BIGINT,
    thumbNum INT,
    favourNum INT,
    userId BIGINT,
    createTime TIMESTAMP,
    updateTime TIMESTAMP,
    isDelete INT NOT NULL DEFAULT 0
);

CREATE TABLE question_submit (
    id BIGINT PRIMARY KEY,
    questionId BIGINT NOT NULL,
    userId BIGINT NOT NULL,
    language VARCHAR(16) NOT NULL,
    code VARCHAR(255) NOT NULL,
    status INT NOT NULL,
    result VARCHAR(32) NOT NULL,
    caseVersion INT NOT NULL,
    retryCount INT NOT NULL,
    passCount INT NOT NULL,
    totalCount INT NOT NULL,
    createTime TIMESTAMP,
    updateTime TIMESTAMP,
    isDelete INT NOT NULL DEFAULT 0
);
