-- =====================================================================
-- МедАналитика: схема БД (PostgreSQL 16)
-- Применяется Flyway автоматически при старте приложения.
-- =====================================================================

-- ---------- Пользователи и роли ----------
CREATE TABLE role (
    id   BIGSERIAL   PRIMARY KEY,
    name VARCHAR(20) NOT NULL UNIQUE
         CHECK (name IN ('DOCTOR', 'STATISTICIAN', 'ADMIN'))
);

CREATE TABLE app_user (            -- "user" зарезервировано в PostgreSQL
    id            BIGSERIAL    PRIMARY KEY,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(255) NOT NULL,
    email         VARCHAR(255),
    role_id       BIGINT       NOT NULL REFERENCES role (id),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,   -- вместо физического удаления
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version       BIGINT       NOT NULL DEFAULT 0       -- оптимистическая блокировка
);
CREATE UNIQUE INDEX uq_app_user_username ON app_user (lower(username));
CREATE INDEX idx_app_user_role ON app_user (role_id);

-- ---------- Справочники ----------
CREATE TABLE department (
    id     BIGSERIAL    PRIMARY KEY,
    name   VARCHAR(128) NOT NULL UNIQUE,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE study_type (          -- тип исследования: «Биохимия крови», «ОАК»
    id     BIGSERIAL    PRIMARY KEY,
    name   VARCHAR(128) NOT NULL UNIQUE,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE analyte (             -- показатель: «Глюкоза», «Гемоглобин»
    id     BIGSERIAL    PRIMARY KEY,
    name   VARCHAR(128) NOT NULL UNIQUE,
    unit   VARCHAR(32),
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE reference_range (     -- референсные значения (нормы)
    id         BIGSERIAL    PRIMARY KEY,
    analyte_id BIGINT       NOT NULL REFERENCES analyte (id),
    sex        CHAR(1)      CHECK (sex IN ('M', 'F')),   -- NULL = для любого пола
    age_from   SMALLINT     CHECK (age_from >= 0),       -- NULL = без ограничения
    age_to     SMALLINT,
    min_value  NUMERIC(14,4),
    max_value  NUMERIC(14,4),
    CHECK (min_value IS NOT NULL OR max_value IS NOT NULL),
    CHECK (min_value IS NULL OR max_value IS NULL OR min_value <= max_value),
    CHECK (age_to IS NULL OR age_from IS NULL OR age_from <= age_to)
);
CREATE INDEX idx_reference_range_analyte ON reference_range (analyte_id);

-- ---------- Пациенты ----------
CREATE TABLE patient (
    id            BIGSERIAL    PRIMARY KEY,
    external_code VARCHAR(64)  UNIQUE,            -- код из внешней системы/файла
    full_name     VARCHAR(255) NOT NULL,
    birth_date    DATE,
    sex           CHAR(1)      CHECK (sex IN ('M', 'F')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_patient_full_name ON patient (lower(full_name));

-- ---------- Импорт файлов ----------
CREATE TABLE import_job (
    id            BIGSERIAL    PRIMARY KEY,
    user_id       BIGINT       NOT NULL REFERENCES app_user (id),
    filename      VARCHAR(255) NOT NULL,
    file_format   VARCHAR(8)   NOT NULL CHECK (file_format IN ('CSV', 'XLSX')),
    status        VARCHAR(16)  NOT NULL
                  CHECK (status IN ('PROCESSING', 'DONE', 'PARTIAL', 'FAILED')),
    total_rows    INTEGER      NOT NULL DEFAULT 0,
    imported_rows INTEGER      NOT NULL DEFAULT 0,
    failed_rows   INTEGER      NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at   TIMESTAMPTZ
);
CREATE INDEX idx_import_job_user ON import_job (user_id, created_at DESC);

CREATE TABLE import_error (        -- ошибки по строкам файла (снижение риска «неверный формат Excel»)
    id            BIGSERIAL    PRIMARY KEY,
    import_job_id BIGINT       NOT NULL REFERENCES import_job (id) ON DELETE CASCADE,
    row_num       INTEGER      NOT NULL,
    message       VARCHAR(500) NOT NULL
);
CREATE INDEX idx_import_error_job ON import_error (import_job_id);

-- ---------- Исследования и результаты ----------
CREATE TABLE study (
    id            BIGSERIAL   PRIMARY KEY,
    patient_id    BIGINT      NOT NULL REFERENCES patient (id),
    study_type_id BIGINT      NOT NULL REFERENCES study_type (id),
    department_id BIGINT      REFERENCES department (id),
    import_job_id BIGINT      REFERENCES import_job (id) ON DELETE SET NULL,
    performed_at  TIMESTAMP   NOT NULL,           -- локальное время учреждения
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- защита от дублей при повторной загрузке одного и того же файла
CREATE UNIQUE INDEX uq_study_identity
    ON study (patient_id, study_type_id, performed_at, COALESCE(department_id, 0));
CREATE INDEX idx_study_performed_at ON study (performed_at);
CREATE INDEX idx_study_patient      ON study (patient_id, performed_at);
CREATE INDEX idx_study_type         ON study (study_type_id);
CREATE INDEX idx_study_department   ON study (department_id);

CREATE TABLE result (
    id         BIGSERIAL     PRIMARY KEY,
    study_id   BIGINT        NOT NULL REFERENCES study (id) ON DELETE CASCADE,
    analyte_id BIGINT        NOT NULL REFERENCES analyte (id),
    value      NUMERIC(14,4) NOT NULL,
    unit       VARCHAR(32),
    status     VARCHAR(8)    NOT NULL DEFAULT 'NORMAL'
               CHECK (status IN ('NORMAL', 'LOW', 'HIGH')),   -- LOW/HIGH = выход за норму
    UNIQUE (study_id, analyte_id)
);
CREATE INDEX idx_result_analyte  ON result (analyte_id);
CREATE INDEX idx_result_abnormal ON result (study_id) WHERE status <> 'NORMAL';

-- ---------- Аудит ----------
CREATE TABLE audit_log (
    id          BIGSERIAL    PRIMARY KEY,
    user_id     BIGINT       REFERENCES app_user (id) ON DELETE SET NULL,
    action      VARCHAR(32)  NOT NULL,        -- LOGIN, USER_CREATE, IMPORT, EXPORT ...
    entity_type VARCHAR(64),
    entity_id   BIGINT,
    details     JSONB,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_created ON audit_log (created_at DESC);
CREATE INDEX idx_audit_user    ON audit_log (user_id);
