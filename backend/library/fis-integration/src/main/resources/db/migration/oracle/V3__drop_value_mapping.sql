-- =========================================================
-- fis-integration — V3: gỡ tính năng ánh xạ giá trị (value mapping)
-- Áp thủ công/DBA (repo không dùng Flyway/Liquibase plugin; ddl-auto = none).
-- Lý do: use-case dùng field mapping qua RESPONSE_EXTRACT/REQUEST_TEMPLATE, không cần value mapping.
-- =========================================================

DROP TABLE ITG_VALUE_MAPPING CASCADE CONSTRAINTS;
DROP SEQUENCE SEQ_ITG_VALUE_MAPPING;
