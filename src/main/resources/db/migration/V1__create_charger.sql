CREATE TABLE charger (
    id       BIGSERIAL    PRIMARY KEY,
    code     VARCHAR(20)  NOT NULL UNIQUE,
    name     VARCHAR(100) NOT NULL,
    location VARCHAR(200) NOT NULL,
    power_kw INTEGER      NOT NULL
);
