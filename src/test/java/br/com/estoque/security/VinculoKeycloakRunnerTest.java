package br.com.estoque.security;

import br.com.estoque.domain.PerfisTeste;
import br.com.estoque.domain.Usuario;
import br.com.estoque.exception.KeycloakIndisponivelException;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VinculoKeycloakRunnerTest {

    @Mock
    private UsuarioRepository repository;
    @Mock
    private KeycloakUsuarios keycloak;

    private final Usuario admin = new Usuario("Admin", "admin@estoque.local", PerfisTeste.ADMIN);
    private final Usuario ana = new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR);
    private VinculoKeycloakRunner runner;

    @BeforeEach
    void setUp() {
        runner = new VinculoKeycloakRunner(repository, keycloak, "admin@estoque.local", "provisoria");
        when(repository.findByKeycloakIdIsNull()).thenReturn(List.of(admin, ana));
    }

    @Test
    void soOAdminInicialRecebeSenha() {
        when(keycloak.criar("Admin", "admin@estoque.local", true, "provisoria")).thenReturn("kc-1");
        when(keycloak.criar("Ana", "ana@estoque.local", true, null)).thenReturn("kc-2");
        runner.vincularPendentes();
        assertThat(admin.getKeycloakId()).isEqualTo("kc-1");
        assertThat(ana.getKeycloakId()).isEqualTo("kc-2");
    }

    @Test
    void aproveitaQuemJaEstaNoKeycloak() {
        when(keycloak.buscarPorEmail(any())).thenReturn(Optional.of("existente"));
        runner.vincularPendentes();
        assertThat(ana.getKeycloakId()).isEqualTo("existente");
        verify(keycloak, never()).criar(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
    }

    @Test
    void keycloakForaDoArNaoDerrubaAApiEATentativaSeguinteResolve() {
        when(keycloak.buscarPorEmail("admin@estoque.local"))
                .thenThrow(new KeycloakIndisponivelException("fora", null)).thenReturn(Optional.of("kc-1"));
        runner.vincularPendentes();
        assertThat(admin.getKeycloakId()).isNull();
        runner.vincularPendentes();
        assertThat(admin.getKeycloakId()).isEqualTo("kc-1");
    }
}
