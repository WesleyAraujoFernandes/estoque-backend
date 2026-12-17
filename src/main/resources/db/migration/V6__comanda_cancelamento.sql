-- Cancelamento de comandas, inclusive já fechadas (com estorno do estoque).
-- encerrada_em/encerrada_por continuam guardando o fechamento; o cancelamento ganha colunas próprias,
-- para que cancelar uma comanda fechada não apague quem fechou e quando.

ALTER TABLE comanda
    ADD COLUMN cancelada_em      TIMESTAMPTZ,
    ADD COLUMN cancelada_por_id  BIGINT REFERENCES usuario (id);

-- Comandas canceladas antes desta versão (sempre abertas): o cancelamento foi o encerramento.
UPDATE comanda
SET cancelada_em = encerrada_em,
    cancelada_por_id = encerrada_por_id
WHERE status = 'CANCELADA';
