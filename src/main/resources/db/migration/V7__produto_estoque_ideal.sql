-- Estoque ideal: até quanto repor quando o saldo chega no mínimo (sugestão = ideal − saldo).
-- Opcional: sem ele, o produto continua avisando que precisa de reposição, só não sugere quantidade.
ALTER TABLE produto
    ADD COLUMN estoque_ideal INTEGER,
    ADD CONSTRAINT ck_produto_estoque_ideal CHECK (estoque_ideal IS NULL OR estoque_ideal > estoque_minimo);
