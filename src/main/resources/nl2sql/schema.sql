-- nl2sql 端到端验证用 SQLite 库表结构
-- 数据由 agent.common.nl2sql.MockDataGenerator 全程序化生成（固定种子随机 mock）

CREATE TABLE customer (
    id          INTEGER PRIMARY KEY,
    name        TEXT,
    id_card     TEXT,
    age         INTEGER,
    gender      TEXT,
    phone       TEXT,
    email       TEXT,
    address     TEXT,
    occupation  TEXT,
    company     TEXT
);

CREATE TABLE policy (
    policy_id          TEXT PRIMARY KEY,
    policyholder_id    INTEGER,
    insured_name       TEXT,
    beneficiary_name   TEXT,
    insurance_type     TEXT,
    premium            REAL,
    payment_years      INTEGER,
    payment_frequency  TEXT,
    sum_insured        REAL,
    start_date         TEXT,
    end_date           TEXT,
    status             TEXT
);

CREATE TABLE claim (
    claim_id       TEXT PRIMARY KEY,
    policy_id      TEXT,
    report_date    TEXT,
    incident_type  TEXT,
    report_amount  REAL,
    paid_amount    REAL,
    pay_date       TEXT,
    status         TEXT
);

CREATE TABLE benefit_payment (
    id              INTEGER PRIMARY KEY,
    policy_id       TEXT,
    benefit_type    TEXT,
    pay_date        TEXT,
    amount          REAL,
    receive_method  TEXT
);
