package br.com.estoque.exception;

/** Conflito com o estado atual, ex.: SKU duplicado (HTTP 409). */
public class ConflitoException extends RuntimeException {
    public ConflitoException(String message) {
        super(message);
    }
}
