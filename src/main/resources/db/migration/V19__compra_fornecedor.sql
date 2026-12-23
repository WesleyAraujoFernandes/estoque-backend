-- De quem foi comprada cada entrada e quanto se pagou. Nulos nas demais movimentações, nas entradas
-- sem compra (devolução, estoque inicial) e nas anteriores a esta versão.
ALTER TABLE movimentacao
    ADD COLUMN fornecedor_id          BIGINT REFERENCES fornecedor (id),
    ADD COLUMN preco_embalagem        NUMERIC(12, 2),
    ADD COLUMN unidades_por_embalagem INTEGER,
    ADD CONSTRAINT ck_movimentacao_compra CHECK (
        (fornecedor_id IS NULL AND preco_embalagem IS NULL AND unidades_por_embalagem IS NULL)
        OR (tipo = 'ENTRADA' AND fornecedor_id IS NOT NULL
            AND preco_embalagem IS NOT NULL AND preco_embalagem > 0
            AND unidades_por_embalagem IS NOT NULL AND unidades_por_embalagem > 0));

CREATE INDEX idx_movimentacao_fornecedor ON movimentacao (fornecedor_id) WHERE fornecedor_id IS NOT NULL;
