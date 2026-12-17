-- Itens de comanda: um produto ocupa uma só linha; mudanças de quantidade ficam registradas.

-- Histórico de alterações de quantidade de um item (novo lançamento somado, botões + e −).
CREATE TABLE comanda_item_alteracao (
    id                   BIGSERIAL PRIMARY KEY,
    comanda_item_id      BIGINT       NOT NULL REFERENCES comanda_item (id) ON DELETE CASCADE,
    quantidade_anterior  INTEGER      NOT NULL,
    quantidade_nova      INTEGER      NOT NULL,
    usuario_id           BIGINT       REFERENCES usuario (id),
    alterado_em          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_comanda_item_alteracao_qtd CHECK (quantidade_anterior >= 0 AND quantidade_nova >= 0)
);

CREATE INDEX idx_comanda_item_alteracao_item ON comanda_item_alteracao (comanda_item_id);

-- Junta linhas repetidas do mesmo produto em comandas ABERTAS (lançadas antes desta regra):
-- a linha mais antiga recebe a soma das quantidades e as observações; as demais são removidas.
-- Comandas fechadas e canceladas ficam como estão (já são histórico).
CREATE TEMPORARY TABLE tmp_itens_repetidos ON COMMIT DROP AS
SELECT ci.comanda_id,
       ci.produto_id,
       min(ci.id)                                    AS manter,
       sum(ci.quantidade)                            AS quantidade,
       string_agg(DISTINCT ci.observacao, '; ')      AS observacao
FROM comanda_item ci
JOIN comanda c ON c.id = ci.comanda_id
WHERE c.status = 'ABERTA' AND NOT ci.cancelado
GROUP BY ci.comanda_id, ci.produto_id
HAVING count(*) > 1;

INSERT INTO comanda_item_alteracao (comanda_item_id, quantidade_anterior, quantidade_nova, usuario_id, alterado_em)
SELECT ci.id, ci.quantidade, r.quantidade, NULL, now()
FROM comanda_item ci
JOIN tmp_itens_repetidos r ON r.manter = ci.id;

UPDATE comanda_item ci
SET quantidade = r.quantidade,
    observacao = left(r.observacao, 200)
FROM tmp_itens_repetidos r
WHERE ci.id = r.manter;

DELETE FROM comanda_item ci
USING tmp_itens_repetidos r
WHERE ci.comanda_id = r.comanda_id
  AND ci.produto_id = r.produto_id
  AND ci.id <> r.manter
  AND NOT ci.cancelado;
