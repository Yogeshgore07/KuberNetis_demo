-- Oracle 10g Express Edition (XE) Schema
-- Auto-created by AppServer.java on startup, or run manually in SQL*Plus / SQL Developer

CREATE TABLE STUDENTS_DEMO (
    ID         NUMBER PRIMARY KEY,
    NAME       VARCHAR2(100) NOT NULL,
    COURSE     VARCHAR2(100) NOT NULL,
    EMAIL      VARCHAR2(150) NOT NULL,
    CREATED_AT DATE DEFAULT SYSDATE
);

CREATE SEQUENCE STUDENTS_DEMO_SEQ
    START WITH 1
    INCREMENT BY 1
    NOCACHE;

-- Optional sample row:
-- INSERT INTO STUDENTS_DEMO (ID, NAME, COURSE, EMAIL)
-- VALUES (STUDENTS_DEMO_SEQ.NEXTVAL, 'Aarav Sharma', 'DevOps & Cloud', 'aarav@example.com');
-- COMMIT;
