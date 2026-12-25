-- O garçom pede o fechamento da conta; quem tem COMANDAS_FECHAR recebe o aviso. Continua gravado depois de fechada.
ALTER TABLE comanda ADD COLUMN fechamento_solicitado_em TIMESTAMPTZ;
ALTER TABLE comanda ADD COLUMN fechamento_solicitado_por_id BIGINT REFERENCES usuario (id);
