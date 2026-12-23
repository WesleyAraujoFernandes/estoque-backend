-- Perfis de acesso deixam de ser fixos: cada um tem as permissões que o administrador marcar.
CREATE TABLE perfil (
    id             BIGSERIAL PRIMARY KEY,
    nome           VARCHAR(50)   NOT NULL,
    descricao      VARCHAR(200),
    -- Acesso total, inclusive a usuários e perfis; não usa perfil_permissao
    admin          BOOLEAN       NOT NULL DEFAULT FALSE,
    criado_em      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uk_perfil_nome ON perfil (lower(nome));
-- Um só perfil de administrador
CREATE UNIQUE INDEX uk_perfil_admin ON perfil (admin) WHERE admin;

CREATE TABLE perfil_permissao (
    perfil_id  BIGINT       NOT NULL REFERENCES perfil (id) ON DELETE CASCADE,
    modulo     VARCHAR(40)  NOT NULL,
    acao       VARCHAR(20)  NOT NULL,
    PRIMARY KEY (perfil_id, modulo, acao)
);

INSERT INTO perfil (nome, descricao, admin) VALUES
    ('Administrador', 'Acesso total, inclusive a usuários e perfis de acesso', TRUE),
    ('Gerente', 'Mantém os cadastros, movimenta o estoque e vê os relatórios', FALSE),
    ('Operador', 'Atende, consulta produtos e movimenta o estoque', FALSE);

-- As mesmas permissões que cada perfil já tinha
INSERT INTO perfil_permissao (perfil_id, modulo, acao)
SELECT p.id, v.modulo, a.acao
FROM (VALUES
    ('Gerente', 'COMANDAS', 'CONSULTAR,INCLUIR,ALTERAR,EXCLUIR'),
    ('Gerente', 'MOVIMENTACOES', 'CONSULTAR,INCLUIR,EXCLUIR'),
    ('Gerente', 'ALERTAS', 'CONSULTAR,ALTERAR'),
    ('Gerente', 'PRODUTOS', 'CONSULTAR,INCLUIR,ALTERAR,EXCLUIR'),
    ('Gerente', 'CATEGORIAS', 'CONSULTAR,INCLUIR,ALTERAR,EXCLUIR'),
    ('Gerente', 'FORNECEDORES', 'CONSULTAR,INCLUIR,ALTERAR,EXCLUIR'),
    ('Gerente', 'GARCONS', 'CONSULTAR,INCLUIR,ALTERAR,EXCLUIR'),
    ('Gerente', 'RELATORIO_VENDAS', 'CONSULTAR'),
    ('Gerente', 'RELATORIO_PRODUTOS', 'CONSULTAR'),
    ('Gerente', 'RELATORIO_ESTOQUE', 'CONSULTAR'),
    ('Gerente', 'RELATORIO_COMPRAS', 'CONSULTAR'),
    ('Gerente', 'RELATORIO_CANCELAMENTOS', 'CONSULTAR'),
    ('Operador', 'COMANDAS', 'CONSULTAR,INCLUIR,ALTERAR'),
    ('Operador', 'MOVIMENTACOES', 'CONSULTAR,INCLUIR'),
    ('Operador', 'PRODUTOS', 'CONSULTAR')
) AS v (perfil, modulo, acoes)
JOIN perfil p ON p.nome = v.perfil
CROSS JOIN LATERAL unnest(string_to_array(v.acoes, ',')) AS a (acao);

ALTER TABLE usuario ADD COLUMN perfil_id BIGINT REFERENCES perfil (id);

UPDATE usuario u
SET perfil_id = p.id
FROM perfil p
WHERE p.nome = CASE u.perfil WHEN 'ADMIN' THEN 'Administrador' WHEN 'GERENTE' THEN 'Gerente' ELSE 'Operador' END;

ALTER TABLE usuario ALTER COLUMN perfil_id SET NOT NULL;
ALTER TABLE usuario DROP COLUMN perfil;
CREATE INDEX ix_usuario_perfil ON usuario (perfil_id);
