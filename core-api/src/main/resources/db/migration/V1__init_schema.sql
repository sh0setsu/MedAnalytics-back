CREATE TABLE app_user (
                          id            BIGSERIAL PRIMARY KEY,
                          username      VARCHAR(64)  NOT NULL UNIQUE,
                          password_hash VARCHAR(100) NOT NULL,
                          role          VARCHAR(20)  NOT NULL,
                          enabled       BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE patient (
                         id         BIGSERIAL PRIMARY KEY,
                         full_name  VARCHAR(255) NOT NULL,
                         birth_date DATE
);
CREATE INDEX idx_patient_full_name ON patient (lower(full_name));

CREATE TABLE reference_range (
                                 id            BIGSERIAL PRIMARY KEY,
                                 analysis_type VARCHAR(128) NOT NULL UNIQUE,
                                 min_value     NUMERIC(14,4),
                                 max_value     NUMERIC(14,4),
                                 unit          VARCHAR(32)
);

CREATE TABLE lab_result (
                            id           BIGSERIAL PRIMARY KEY,
                            patient_id   BIGINT        NOT NULL REFERENCES patient (id),
                            study_date   DATE          NOT NULL,
                            analysis_type VARCHAR(128) NOT NULL,
                            result_value NUMERIC(14,4) NOT NULL,
                            unit         VARCHAR(32),
                            department   VARCHAR(128),
                            critical     BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_result_date       ON lab_result (study_date);
CREATE INDEX idx_result_type       ON lab_result (analysis_type);
CREATE INDEX idx_result_patient    ON lab_result (patient_id);
CREATE INDEX idx_result_department ON lab_result (department);