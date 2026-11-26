-- 短链表
CREATE TABLE IF NOT EXISTS t_link (
    id          BIGINT       NOT NULL PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL,
    url         VARCHAR(2048) NOT NULL,
    expire_at   BIGINT,
    create_time BIGINT       NOT NULL,
    status      TINYINT      NOT NULL DEFAULT 1
);

-- 短码唯一索引：并发创建同一个自定义短码时，由数据库兜底
CREATE UNIQUE INDEX IF NOT EXISTS uk_code ON t_link (code);

-- 号段表：号段发号器的持久化游标
CREATE TABLE IF NOT EXISTS id_segment (
    biz_tag     VARCHAR(64) NOT NULL PRIMARY KEY,
    max_id      BIGINT      NOT NULL,
    step        INT         NOT NULL,
    update_time BIGINT      NOT NULL
);

INSERT INTO id_segment (biz_tag, max_id, step, update_time)
SELECT 'short_link', 0, 1000, 0
WHERE NOT EXISTS (SELECT 1 FROM id_segment WHERE biz_tag = 'short_link');
