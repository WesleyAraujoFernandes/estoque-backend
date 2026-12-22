package br.com.estoque.domain;

/**
 * Taxa de serviço não paga pelo cliente não é motivo: naquela comanda o garçom simplesmente não recebe comissão,
 * e um desconto cobraria duas vezes.
 */
public enum MotivoDesconto {
    QUEBRA_UTENSILIO, OUTRO
}
