-- Um produto pode ter vários fornecedores, cada um com seu preço e sua embalagem.
CREATE TABLE produto_fornecedor (
    id                      BIGSERIAL PRIMARY KEY,
    produto_id              BIGINT          NOT NULL REFERENCES produto (id),
    fornecedor_id           BIGINT          NOT NULL REFERENCES fornecedor (id),
    -- Preço da embalagem inteira (pack, engradado...). Nulo: ainda sem preço, fica fora da comparação
    preco_embalagem         NUMERIC(12, 2),
    unidades_por_embalagem  INTEGER         NOT NULL DEFAULT 1,
    -- Última mudança de preço ou embalagem
    preco_atualizado_em     TIMESTAMPTZ,
    CONSTRAINT uk_produto_fornecedor UNIQUE (produto_id, fornecedor_id),
    CONSTRAINT ck_produto_fornecedor_preco CHECK (preco_embalagem > 0),
    CONSTRAINT ck_produto_fornecedor_unidades CHECK (unidades_por_embalagem > 0)
);

CREATE INDEX idx_produto_fornecedor_fornecedor ON produto_fornecedor (fornecedor_id);

-- O fornecedor único de cada produto vira o primeiro da lista, com o preço de custo atual por unidade.
INSERT INTO produto_fornecedor (produto_id, fornecedor_id, preco_embalagem, preco_atualizado_em)
SELECT id, fornecedor_id, nullif(preco_custo, 0), CASE WHEN preco_custo > 0 THEN now() END
FROM produto
WHERE fornecedor_id IS NOT NULL;

ALTER TABLE produto DROP COLUMN fornecedor_id;
