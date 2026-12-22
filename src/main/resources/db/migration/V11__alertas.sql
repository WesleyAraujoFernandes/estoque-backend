-- Alertas de estoque mostrados no login (ADMIN/GERENTE). Uma linha por produto que já entrou em alerta:
-- ela é fechada quando o produto é reposto e reaberta (com nova data) se o saldo baixar de novo.
-- Assim "ativo" e "periodicidade" escolhidos no módulo de alertas não se perdem entre uma vez e outra.
CREATE TABLE alerta (
    id             BIGSERIAL    PRIMARY KEY,
    produto_id     BIGINT       NOT NULL REFERENCES produto (id) ON DELETE CASCADE,
    -- 1 = baixa, 2 = média, 3 = alta (número para ordenar direto no banco)
    importancia    SMALLINT     NOT NULL,
    -- Desligado, não aparece no login de ninguém
    ativo          BOOLEAN      NOT NULL DEFAULT TRUE,
    periodicidade  VARCHAR(15)  NOT NULL DEFAULT 'A_CADA_LOGIN',
    criado_em      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Preenchido quando o produto sai da situação de alerta
    encerrado_em   TIMESTAMPTZ,
    CONSTRAINT uk_alerta_produto UNIQUE (produto_id),
    CONSTRAINT ck_alerta_importancia CHECK (importancia BETWEEN 1 AND 3),
    CONSTRAINT ck_alerta_periodicidade CHECK (periodicidade IN ('A_CADA_LOGIN', 'DIARIA', 'SEMANAL'))
);

-- O que cada usuário já viu ou descartou. Apagado quando o alerta reabre ou fica mais grave.
CREATE TABLE alerta_usuario (
    id             BIGSERIAL    PRIMARY KEY,
    alerta_id      BIGINT       NOT NULL REFERENCES alerta (id) ON DELETE CASCADE,
    usuario_id     BIGINT       NOT NULL REFERENCES usuario (id) ON DELETE CASCADE,
    exibido_em     TIMESTAMPTZ,
    descartado_em  TIMESTAMPTZ,
    CONSTRAINT uk_alerta_usuario UNIQUE (alerta_id, usuario_id)
);

CREATE INDEX ix_alerta_usuario_usuario ON alerta_usuario (usuario_id);
