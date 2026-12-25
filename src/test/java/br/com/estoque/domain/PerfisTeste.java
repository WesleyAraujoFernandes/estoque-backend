package br.com.estoque.domain;

import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/** Os perfis que as migrações criam. */
public final class PerfisTeste {

    public static final Perfil ADMIN = admin();
    public static final Perfil GERENTE = com(2L, "Gerente", Permissao.TODAS);
    public static final Perfil OPERADOR = com(3L, "Operador", "COMANDAS_CONSULTAR", "COMANDAS_INCLUIR",
            "COMANDAS_ALTERAR", "COMANDAS_FECHAR", "MOVIMENTACOES_CONSULTAR", "MOVIMENTACOES_INCLUIR", "PRODUTOS_CONSULTAR");

    /** Criado na V24. */
    public static final Perfil GARCOM = com(5L, "Garçom", "COMANDAS_CONSULTAR", "COMANDAS_INCLUIR", "COMANDAS_ALTERAR");

    private PerfisTeste() {
    }

    public static Perfil com(Long id, String nome, String... codigos) {
        Set<String> pedidos = new HashSet<>(Arrays.asList(codigos));
        Set<Permissao> permissoes = Permissao.TODAS.stream().filter(p -> pedidos.remove(p.codigo()))
                .collect(Collectors.toSet());
        if (!pedidos.isEmpty()) {
            throw new IllegalArgumentException("Permissões que não existem: " + pedidos);
        }
        return com(id, nome, permissoes);
    }

    private static Perfil com(Long id, String nome, Set<Permissao> permissoes) {
        Perfil perfil = new Perfil(nome, null, permissoes);
        ReflectionTestUtils.setField(perfil, "id", id);
        return perfil;
    }

    private static Perfil admin() {
        Perfil perfil = com(1L, "Administrador", Set.of());
        ReflectionTestUtils.setField(perfil, "admin", true);
        return perfil;
    }
}
