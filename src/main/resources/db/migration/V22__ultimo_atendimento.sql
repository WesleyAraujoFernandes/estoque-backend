-- Último atendimento da mesa: pinta o painel de comandas conforme o tempo sem atendimento.
-- Conta a abertura, os pedidos (novo item ou aumento de quantidade) e a visita registrada pelo garçom.
ALTER TABLE comanda ADD COLUMN ultimo_atendimento_em TIMESTAMPTZ;

UPDATE comanda c
SET ultimo_atendimento_em = GREATEST(
        c.aberta_em,
        (SELECT max(i.lancado_em) FROM comanda_item i WHERE i.comanda_id = c.id),
        (SELECT max(a.alterado_em)
         FROM comanda_item_alteracao a
         JOIN comanda_item i ON i.id = a.comanda_item_id
         WHERE i.comanda_id = c.id AND a.quantidade_nova > a.quantidade_anterior));

ALTER TABLE comanda ALTER COLUMN ultimo_atendimento_em SET NOT NULL;
ALTER TABLE comanda ALTER COLUMN ultimo_atendimento_em SET DEFAULT now();
