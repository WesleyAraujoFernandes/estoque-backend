-- Garçom da comanda e comissão calculada no fechamento.
-- Sem garçom: vendas de balcão e comandas abertas antes desta versão.

ALTER TABLE comanda
    ADD COLUMN garcom_id            BIGINT REFERENCES garcom (id),
    -- Gravados no fechamento: mudar o cadastro do garçom depois não altera comissões passadas.
    -- Turno e dia são os da abertura; na madrugada, o dia é o do início do turno da noite.
    ADD COLUMN comissao_turno       VARCHAR(10),
    ADD COLUMN comissao_data        DATE,
    ADD COLUMN comissao_percentual  NUMERIC(5, 2),
    -- Zero quando o cliente não pagou a taxa de serviço
    ADD COLUMN comissao_valor       NUMERIC(12, 2),
    ADD CONSTRAINT ck_comanda_comissao_turno CHECK (comissao_turno IN ('MANHA', 'TARDE', 'NOITE')),
    ADD CONSTRAINT ck_comanda_comissao_percentual CHECK (comissao_percentual BETWEEN 0 AND 100),
    ADD CONSTRAINT ck_comanda_comissao_valor CHECK (comissao_valor >= 0);

CREATE INDEX idx_comanda_garcom_comissao ON comanda (garcom_id, comissao_data);

-- Salário vigente a partir de cada mês (dia 1º): um reajuste não altera o extrato dos meses anteriores.
CREATE TABLE garcom_salario (
    garcom_id  BIGINT          NOT NULL REFERENCES garcom (id) ON DELETE CASCADE,
    mes        DATE            NOT NULL,
    -- Zero: recebe só comissão
    valor      NUMERIC(12, 2)  NOT NULL,
    PRIMARY KEY (garcom_id, mes),
    CONSTRAINT ck_garcom_salario_mes CHECK (extract(DAY FROM mes) = 1),
    CONSTRAINT ck_garcom_salario_valor CHECK (valor >= 0)
);

INSERT INTO garcom_salario (garcom_id, mes, valor)
SELECT id, date_trunc('month', criado_em AT TIME ZONE 'America/Sao_Paulo')::date, coalesce(salario_fixo, 0)
FROM garcom;
