-- Login próprio do garçom: as comandas que ele abre saem no nome dele e ele vê o próprio extrato.
ALTER TABLE usuario ADD COLUMN garcom_id BIGINT REFERENCES garcom (id);
-- Cada garçom tem no máximo um login
CREATE UNIQUE INDEX uk_usuario_garcom ON usuario (garcom_id);

-- Fechar a conta deixa de fazer parte de ALTERAR. Quem já fechava continua fechando.
INSERT INTO perfil_permissao (perfil_id, modulo, acao)
SELECT perfil_id, modulo, 'FECHAR' FROM perfil_permissao WHERE modulo = 'COMANDAS' AND acao = 'ALTERAR';

-- Só recebe as permissões se for criado aqui: um perfil "Garçom" que já exista fica como está
WITH novo AS (
    INSERT INTO perfil (nome, descricao)
    SELECT 'Garçom', 'Abre comandas no próprio nome e lança pedidos; não fecha a conta'
    WHERE NOT EXISTS (SELECT 1 FROM perfil WHERE lower(nome) = lower('Garçom'))
    RETURNING id
)
INSERT INTO perfil_permissao (perfil_id, modulo, acao)
SELECT novo.id, 'COMANDAS', a.acao FROM novo CROSS JOIN (VALUES ('CONSULTAR'), ('INCLUIR'), ('ALTERAR')) AS a (acao);
