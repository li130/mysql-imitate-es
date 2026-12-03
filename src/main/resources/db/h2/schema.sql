-- H2 开发环境建表脚本。
-- 已存在的旧库会自动补 created_at 字段，不会清空数据。

CREATE TABLE IF NOT EXISTS articles (
    id VARCHAR(36) PRIMARY KEY,
    title VARCHAR(255),
    content TEXT,
    created_at DATETIME,
    updated_at DATETIME
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE articles ADD COLUMN IF NOT EXISTS created_at DATETIME;

CREATE INDEX IF NOT EXISTS idx_articles_created_at ON articles(created_at);

CREATE TABLE IF NOT EXISTS article_inverted_index (
    id VARCHAR(36) PRIMARY KEY,
    term VARCHAR(64) NOT NULL,
    article_id VARCHAR(36) NOT NULL,
    field TINYINT NOT NULL DEFAULT 1,
    term_freq INT NOT NULL DEFAULT 1,
    positions TEXT DEFAULT NULL,
    UNIQUE KEY uk_term_article_field (term, article_id, field),
    KEY idx_article_field (article_id, field),
    KEY idx_term_field (term, field)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE article_inverted_index ALTER COLUMN positions TEXT;

CREATE TABLE IF NOT EXISTS article_stats (
    article_id VARCHAR(36) NOT NULL,
    field TINYINT NOT NULL,
    doc_length INT NOT NULL,
    PRIMARY KEY (article_id, field),
    KEY idx_field_len (field, doc_length)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS global_stats (
    field TINYINT PRIMARY KEY,
    total_docs BIGINT NOT NULL,
    sum_doc_len BIGINT NOT NULL,
    avg_doc_len DOUBLE NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
