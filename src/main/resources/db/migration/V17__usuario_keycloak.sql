-- Vínculo do usuário do sistema com o usuário do Keycloak, que guarda a senha e faz o login (claim "sub" do token).
-- Nulo enquanto o vínculo não é criado. Perfil e situação continuam nesta tabela.
ALTER TABLE usuario ADD COLUMN keycloak_id VARCHAR(36);

ALTER TABLE usuario ADD CONSTRAINT uk_usuario_keycloak UNIQUE (keycloak_id);
