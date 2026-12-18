-- Avisos de estoque baixo: cada ADMIN/GERENTE configura os seus (canais e periodicidade)
-- e confirma o recebimento. Uma linha por usuário que configurou.
CREATE TABLE aviso_estoque (
    usuario_id            BIGINT       PRIMARY KEY REFERENCES usuario (id) ON DELETE CASCADE,
    ativo                 BOOLEAN      NOT NULL DEFAULT FALSE,
    -- Canais separados por vírgula: EMAIL, SMS, WHATSAPP
    canais                VARCHAR(50)  NOT NULL DEFAULT 'EMAIL',
    -- INTERVALO: a cada N horas. DIARIO: todo dia no horário.
    modo                  VARCHAR(10)  NOT NULL DEFAULT 'INTERVALO',
    intervalo_horas       INT,
    horario               TIME,
    -- Desde quando vale a periodicidade atual (ativação ou mudança)
    periodo_desde         TIMESTAMPTZ,
    -- Última verificação em que não havia nada a avisar (evita aviso fora do horário diário)
    livre_em              TIMESTAMPTZ,
    ultimo_envio_em       TIMESTAMPTZ,
    ultimo_erro           VARCHAR(300),
    -- Ids dos produtos avisados e ainda não confirmados / já confirmados (separados por vírgula)
    produtos_notificados  TEXT         NOT NULL DEFAULT '',
    produtos_confirmados  TEXT         NOT NULL DEFAULT '',
    -- Link de confirmação do aviso em aberto (vale até ser usado)
    token_confirmacao     VARCHAR(64),
    confirmado_em         TIMESTAMPTZ,
    atualizado_em         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_aviso_estoque_modo CHECK (modo IN ('INTERVALO', 'DIARIO')),
    CONSTRAINT ck_aviso_estoque_intervalo CHECK (intervalo_horas IS NULL OR intervalo_horas BETWEEN 1 AND 24),
    CONSTRAINT ck_aviso_estoque_periodo CHECK (
        (modo = 'INTERVALO' AND intervalo_horas IS NOT NULL) OR (modo = 'DIARIO' AND horario IS NOT NULL))
);

CREATE UNIQUE INDEX uk_aviso_estoque_token ON aviso_estoque (token_confirmacao);
