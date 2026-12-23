-- O login é do Keycloak, que guarda as senhas: os hashes do login antigo deixam de existir aqui.
ALTER TABLE usuario DROP COLUMN senha;
