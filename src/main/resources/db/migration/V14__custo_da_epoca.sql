-- Custo do produto gravado em cada venda e movimentação: reajustes não alteram margem e perdas passadas.
-- Registros anteriores não têm o custo da época: ficam com o custo de hoje, como estimativa, e não mudam mais.

-- Gravado no fechamento, quando o estoque é baixado. Nulo em comanda aberta, item cancelado
-- e comanda cancelada antes de fechar.
ALTER TABLE comanda_item ADD COLUMN custo_unitario NUMERIC(12, 2);

UPDATE comanda_item i
SET custo_unitario = p.preco_custo
FROM comanda c, produto p
WHERE c.id = i.comanda_id AND p.id = i.produto_id
  AND c.total IS NOT NULL AND NOT i.cancelado;

-- Custo do produto logo após a movimentação. Diferente de custo_unitario, que é o informado na entrada.
ALTER TABLE movimentacao ADD COLUMN custo_produto NUMERIC(12, 2);

UPDATE movimentacao m
SET custo_produto = coalesce(m.custo_unitario, p.preco_custo)
FROM produto p
WHERE p.id = m.produto_id;

ALTER TABLE movimentacao ALTER COLUMN custo_produto SET NOT NULL;
