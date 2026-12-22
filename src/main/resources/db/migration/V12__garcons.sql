-- Garçons: comissão, salário fixo, dias de trabalho e descontos (quebra de utensílios etc.).

CREATE TABLE garcom (
    id                 BIGSERIAL      PRIMARY KEY,
    nome               VARCHAR(100)   NOT NULL,
    turno_preferencial VARCHAR(10)    NOT NULL,
    -- Porcentagem usada quando não há uma própria para o turno nem para o dia
    comissao_padrao    NUMERIC(5, 2)  NOT NULL DEFAULT 10,
    -- Mensal, além da comissão. Nulo: recebe só comissão
    salario_fixo       NUMERIC(12, 2),
    ativo              BOOLEAN        NOT NULL DEFAULT TRUE,
    criado_em          TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT ck_garcom_turno CHECK (turno_preferencial IN ('MANHA', 'TARDE', 'NOITE')),
    CONSTRAINT ck_garcom_comissao CHECK (comissao_padrao BETWEEN 0 AND 100),
    CONSTRAINT ck_garcom_salario CHECK (salario_fixo IS NULL OR salario_fixo >= 0)
);

CREATE TABLE garcom_dia_trabalho (
    garcom_id  BIGINT      NOT NULL REFERENCES garcom (id) ON DELETE CASCADE,
    dia        VARCHAR(3)  NOT NULL,
    PRIMARY KEY (garcom_id, dia),
    CONSTRAINT ck_garcom_dia CHECK (dia IN ('SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SAB', 'DOM'))
);

-- Só os turnos e dias com porcentagem diferente da padrão. Se turno e dia tiverem, vale a maior.
CREATE TABLE garcom_comissao_turno (
    garcom_id   BIGINT         NOT NULL REFERENCES garcom (id) ON DELETE CASCADE,
    turno       VARCHAR(10)    NOT NULL,
    percentual  NUMERIC(5, 2)  NOT NULL,
    PRIMARY KEY (garcom_id, turno),
    CONSTRAINT ck_garcom_comissao_turno CHECK (turno IN ('MANHA', 'TARDE', 'NOITE')),
    CONSTRAINT ck_garcom_comissao_turno_pct CHECK (percentual BETWEEN 0 AND 100)
);

CREATE TABLE garcom_comissao_dia (
    garcom_id   BIGINT         NOT NULL REFERENCES garcom (id) ON DELETE CASCADE,
    dia         VARCHAR(3)     NOT NULL,
    percentual  NUMERIC(5, 2)  NOT NULL,
    PRIMARY KEY (garcom_id, dia),
    CONSTRAINT ck_garcom_comissao_dia CHECK (dia IN ('SEG', 'TER', 'QUA', 'QUI', 'SEX', 'SAB', 'DOM')),
    CONSTRAINT ck_garcom_comissao_dia_pct CHECK (percentual BETWEEN 0 AND 100)
);

-- Nunca é apagado: um lançamento errado é cancelado e continua no histórico.
CREATE TABLE garcom_desconto (
    id                BIGSERIAL       PRIMARY KEY,
    garcom_id         BIGINT          NOT NULL REFERENCES garcom (id),
    motivo            VARCHAR(20)     NOT NULL,
    descricao         VARCHAR(300)    NOT NULL,
    valor             NUMERIC(12, 2)  NOT NULL,
    -- Dia em que aconteceu
    data              DATE            NOT NULL,
    lancado_em        TIMESTAMPTZ     NOT NULL DEFAULT now(),
    lancado_por_id    BIGINT          REFERENCES usuario (id),
    cancelado_em      TIMESTAMPTZ,
    cancelado_por_id  BIGINT          REFERENCES usuario (id),
    CONSTRAINT ck_garcom_desconto_motivo CHECK (motivo IN ('QUEBRA_UTENSILIO', 'OUTRO')),
    CONSTRAINT ck_garcom_desconto_valor CHECK (valor > 0)
);

CREATE INDEX idx_garcom_desconto_garcom ON garcom_desconto (garcom_id, data DESC);
