-- Venda de balcão: o cliente compra, paga na hora e vai embora.
-- É uma comanda de tipo BALCAO, criada já fechada (estoque baixado na hora), com numeração própria.

ALTER TABLE comanda
    ADD COLUMN tipo VARCHAR(10) NOT NULL DEFAULT 'MESA',
    ADD CONSTRAINT ck_comanda_tipo CHECK (tipo IN ('MESA', 'BALCAO'));

-- Venda de balcão nunca fica aberta: o índice de número único entre as abertas continua valendo só para as de mesa.

CREATE SEQUENCE venda_balcao_numero_seq START WITH 1;

CREATE INDEX idx_comanda_tipo_encerrada ON comanda (tipo, encerrada_em);
