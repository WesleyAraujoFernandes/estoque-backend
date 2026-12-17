CREATE TABLE categoria (
    id          BIGSERIAL PRIMARY KEY,
    nome        VARCHAR(100)  NOT NULL,
    descricao   VARCHAR(500),
    criado_em   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uk_categoria_nome UNIQUE (nome)
);

CREATE TABLE fornecedor (
    id          BIGSERIAL PRIMARY KEY,
    nome        VARCHAR(150)  NOT NULL,
    cnpj        VARCHAR(14),
    email       VARCHAR(150),
    telefone    VARCHAR(20),
    ativo       BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT uk_fornecedor_cnpj UNIQUE (cnpj)
);

CREATE TABLE produto (
    id              BIGSERIAL PRIMARY KEY,
    sku             VARCHAR(50)    NOT NULL,
    nome            VARCHAR(150)   NOT NULL,
    descricao       VARCHAR(1000),
    unidade         VARCHAR(10)    NOT NULL,
    preco_custo     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    preco_venda     NUMERIC(12, 2) NOT NULL DEFAULT 0,
    quantidade      INTEGER        NOT NULL DEFAULT 0,
    estoque_minimo  INTEGER        NOT NULL DEFAULT 0,
    ativo           BOOLEAN        NOT NULL DEFAULT TRUE,
    categoria_id    BIGINT         NOT NULL REFERENCES categoria (id),
    fornecedor_id   BIGINT         REFERENCES fornecedor (id),
    versao          BIGINT         NOT NULL DEFAULT 0,
    criado_em       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    atualizado_em   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT uk_produto_sku UNIQUE (sku),
    CONSTRAINT ck_produto_quantidade CHECK (quantidade >= 0),
    CONSTRAINT ck_produto_estoque_minimo CHECK (estoque_minimo >= 0),
    CONSTRAINT ck_produto_precos CHECK (preco_custo >= 0 AND preco_venda >= 0)
);

CREATE INDEX idx_produto_categoria ON produto (categoria_id);
CREATE INDEX idx_produto_fornecedor ON produto (fornecedor_id);
CREATE INDEX idx_produto_nome ON produto (lower(nome));

CREATE TABLE movimentacao (
    id               BIGSERIAL PRIMARY KEY,
    produto_id       BIGINT         NOT NULL REFERENCES produto (id),
    tipo             VARCHAR(20)    NOT NULL,
    quantidade       INTEGER        NOT NULL,
    saldo_anterior   INTEGER        NOT NULL,
    saldo_posterior  INTEGER        NOT NULL,
    custo_unitario   NUMERIC(12, 2),
    documento        VARCHAR(60),
    observacao       VARCHAR(500),
    data_movimentacao TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_movimentacao_tipo CHECK (tipo IN ('ENTRADA', 'SAIDA', 'AJUSTE')),
    CONSTRAINT ck_movimentacao_quantidade CHECK (quantidade >= 0)
);

CREATE INDEX idx_movimentacao_produto ON movimentacao (produto_id);
CREATE INDEX idx_movimentacao_data ON movimentacao (data_movimentacao DESC);
