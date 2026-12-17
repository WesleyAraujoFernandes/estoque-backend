-- Comandas: atendimento de balcão/mesa (padarias, bares, restaurantes, lanchonetes).
-- O estoque só é baixado no fechamento (uma SAIDA por produto, documento "Comanda N").

CREATE TABLE comanda (
    id                   BIGSERIAL PRIMARY KEY,
    numero               INTEGER        NOT NULL,
    mesa                 VARCHAR(20),
    cliente              VARCHAR(100),
    observacao           VARCHAR(500),
    status               VARCHAR(20)    NOT NULL DEFAULT 'ABERTA',
    -- Valores gravados no fechamento (ou no cancelamento, só o subtotal)
    subtotal             NUMERIC(12, 2),
    taxa_servico         NUMERIC(12, 2),
    desconto             NUMERIC(12, 2),
    total                NUMERIC(12, 2),
    troco                NUMERIC(12, 2),
    pessoas              INTEGER,
    motivo_cancelamento  VARCHAR(500),
    aberta_em            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    aberta_por_id        BIGINT         REFERENCES usuario (id),
    encerrada_em         TIMESTAMPTZ,
    encerrada_por_id     BIGINT         REFERENCES usuario (id),
    versao               BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT ck_comanda_status CHECK (status IN ('ABERTA', 'FECHADA', 'CANCELADA')),
    CONSTRAINT ck_comanda_numero CHECK (numero > 0),
    CONSTRAINT ck_comanda_pessoas CHECK (pessoas IS NULL OR pessoas > 0),
    CONSTRAINT ck_comanda_valores CHECK (
        coalesce(subtotal, 0) >= 0 AND coalesce(taxa_servico, 0) >= 0 AND coalesce(desconto, 0) >= 0
        AND coalesce(total, 0) >= 0 AND coalesce(troco, 0) >= 0)
);

-- Não pode haver duas comandas ABERTAS com o mesmo número (o cartão volta a ser usado depois de fechada).
CREATE UNIQUE INDEX uk_comanda_numero_aberta ON comanda (numero) WHERE status = 'ABERTA';
CREATE INDEX idx_comanda_status ON comanda (status);
CREATE INDEX idx_comanda_encerrada_em ON comanda (encerrada_em DESC);

CREATE TABLE comanda_item (
    id                BIGSERIAL PRIMARY KEY,
    comanda_id        BIGINT         NOT NULL REFERENCES comanda (id),
    produto_id        BIGINT         NOT NULL REFERENCES produto (id),
    quantidade        INTEGER        NOT NULL,
    -- Preço de venda no momento do lançamento
    preco_unitario    NUMERIC(12, 2) NOT NULL,
    observacao        VARCHAR(200),
    lancado_em        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    lancado_por_id    BIGINT         REFERENCES usuario (id),
    cancelado         BOOLEAN        NOT NULL DEFAULT FALSE,
    cancelado_em      TIMESTAMPTZ,
    cancelado_por_id  BIGINT         REFERENCES usuario (id),
    CONSTRAINT ck_comanda_item_quantidade CHECK (quantidade > 0),
    CONSTRAINT ck_comanda_item_preco CHECK (preco_unitario >= 0)
);

CREATE INDEX idx_comanda_item_comanda ON comanda_item (comanda_id);
CREATE INDEX idx_comanda_item_produto ON comanda_item (produto_id);

CREATE TABLE comanda_pagamento (
    id          BIGSERIAL PRIMARY KEY,
    comanda_id  BIGINT         NOT NULL REFERENCES comanda (id),
    forma       VARCHAR(20)    NOT NULL,
    valor       NUMERIC(12, 2) NOT NULL,
    CONSTRAINT ck_comanda_pagamento_forma CHECK (forma IN ('DINHEIRO', 'PIX', 'DEBITO', 'CREDITO')),
    CONSTRAINT ck_comanda_pagamento_valor CHECK (valor > 0)
);

CREATE INDEX idx_comanda_pagamento_comanda ON comanda_pagamento (comanda_id);
