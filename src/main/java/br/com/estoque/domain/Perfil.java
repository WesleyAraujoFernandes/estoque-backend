package br.com.estoque.domain;

/**
 * Perfis de acesso. No Spring Security cada um vira a authority "ROLE_" + nome.
 * <ul>
 *   <li>ADMIN: tudo, inclusive gerenciar usuários.</li>
 *   <li>GERENTE: consulta, mantém cadastros (categorias, fornecedores, produtos) e movimenta estoque.</li>
 *   <li>OPERADOR: consulta e movimenta estoque.</li>
 * </ul>
 */
public enum Perfil {
    ADMIN,
    GERENTE,
    OPERADOR
}
