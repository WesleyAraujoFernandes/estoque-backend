package br.com.estoque.exception;

/** O Keycloak não respondeu ou recusou uma operação que o sistema deveria poder fazer. */
public class KeycloakIndisponivelException extends RuntimeException {

    public KeycloakIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
