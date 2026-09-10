-- 会话持久化表结构（幂等，可重复执行）
-- chat_session：一个会话一行；chat_message：会话下的历史消息。

CREATE TABLE IF NOT EXISTS chat_session (
    id             VARCHAR(64)  NOT NULL,
    created_at     DATETIME(3)  NOT NULL,
    last_active_at DATETIME(3)  NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS chat_message (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    session_id VARCHAR(64) NOT NULL,
    seq        INT         NOT NULL,
    role       VARCHAR(16) NOT NULL,
    content    MEDIUMTEXT,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_session_seq (session_id, seq),
    CONSTRAINT fk_chat_message_session
        FOREIGN KEY (session_id) REFERENCES chat_session (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
