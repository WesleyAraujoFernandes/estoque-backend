CREATE TABLE usuario (
    id             BIGSERIAL PRIMARY KEY,
    nome           VARCHAR(100)  NOT NULL,
    email          VARCHAR(150)  NOT NULL,
    senha          VARCHAR(100)  NOT NULL,
    perfil         VARCHAR(20)   NOT NULL,
    ativo          BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ck_usuario_perfil CHECK (perfil IN ('ADMIN', 'GERENTE', 'OPERADOR'))
);

-- E-mail único sem diferenciar maiúsculas de minúsculas
CREATE UNIQUE INDEX uk_usuario_email ON usuario (lower(email));
