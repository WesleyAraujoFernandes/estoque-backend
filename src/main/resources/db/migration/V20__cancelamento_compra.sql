-- Cancelamento de compra: a entrada fica marcada e uma saída de estorno acerta o saldo.
ALTER TABLE movimentacao
    ADD COLUMN cancelada_em               TIMESTAMPTZ,
    ADD COLUMN cancelada_por_id           BIGINT REFERENCES usuario (id),
    ADD COLUMN motivo_cancelamento        VARCHAR(500),
    -- O que a entrada mudou no cadastro, para poder desfazer. Custo nulo: entrada sem custo ou anterior a
    -- esta versão. Unidades nulas numa compra com custo: o fornecedor ainda não era do produto.
    ADD COLUMN custo_anterior             NUMERIC(12, 2),
    ADD COLUMN preco_embalagem_anterior   NUMERIC(12, 2),
    ADD COLUMN unidades_anterior          INTEGER,
    ADD CONSTRAINT ck_movimentacao_cancelamento CHECK (
        (cancelada_em IS NULL AND cancelada_por_id IS NULL AND motivo_cancelamento IS NULL)
        OR (fornecedor_id IS NOT NULL AND cancelada_em IS NOT NULL
            AND cancelada_por_id IS NOT NULL AND motivo_cancelamento IS NOT NULL));
