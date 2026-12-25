package br.com.estoque.service;

import br.com.estoque.domain.Garcom;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.PerfisTeste;
import br.com.estoque.domain.Turno;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.UsuarioDtos.UsuarioAtualizacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioCriacaoRequest;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.GarcomRepository;
import br.com.estoque.repository.PerfilRepository;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.security.KeycloakUsuarios;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository repository;
    @Mock
    private PerfilRepository perfilRepository;
    @Mock
    private GarcomRepository garcomRepository;
    @Mock
    private KeycloakUsuarios keycloak;

    private UsuarioService service;
    private Usuario admin;

    @BeforeEach
    void setUp() {
        service = new UsuarioService(repository, perfilRepository, keycloak, garcomRepository);
        admin = new Usuario("Admin", "admin@estoque.local", PerfisTeste.ADMIN);
        ReflectionTestUtils.setField(admin, "id", 1L);
        for (Perfil p : List.of(PerfisTeste.ADMIN, PerfisTeste.GERENTE, PerfisTeste.OPERADOR)) {
            lenient().when(perfilRepository.findById(p.getId())).thenReturn(Optional.of(p));
        }
    }

    @Test
    void criaNoKeycloakComEmailMinusculo() {
        when(keycloak.criar("Ana", "ana@estoque.local", true, "12345678")).thenReturn("kc-ana");
        var resp = service.criar(new UsuarioCriacaoRequest("Ana", " Ana@Estoque.Local ", "12345678", PerfisTeste.OPERADOR.getId(), null));
        assertThat(resp.email()).isEqualTo("ana@estoque.local");
        verify(repository, times(2)).saveAndFlush(argThat(u -> "kc-ana".equals(u.getKeycloakId())));
    }

    @Test
    void desfazNoKeycloakSeNaoConseguirGravarOVinculo() {
        when(keycloak.criar(any(), any(), anyBoolean(), any())).thenReturn("kc-ana");
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0))
                .thenThrow(new DataIntegrityViolationException("falhou"));
        assertThatThrownBy(() -> service.criar(
                new UsuarioCriacaoRequest("Ana", "ana@estoque.local", "12345678", PerfisTeste.OPERADOR.getId(), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(keycloak).excluir("kc-ana");
    }

    @Test
    void levaAlteracaoESenhaParaOKeycloak() {
        Usuario ana = new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR);
        ana.vincularKeycloak("kc-ana");
        when(repository.findById(2L)).thenReturn(Optional.of(ana));

        service.atualizar(2L, new UsuarioAtualizacaoRequest("Ana Souza", "ana.souza@estoque.local",
                PerfisTeste.OPERADOR.getId(), false, null), 1L);
        verify(keycloak).atualizar("kc-ana", "Ana Souza", "ana.souza@estoque.local", false);

        service.redefinirSenha(2L, "provisoria-1");
        verify(keycloak).redefinirSenha("kc-ana", "provisoria-1");
    }

    @Test
    void recusaEmailDuplicado() {
        when(repository.existsByEmailIgnoreCase("ana@estoque.local")).thenReturn(true);
        assertThatThrownBy(() -> service.criar(
                new UsuarioCriacaoRequest("Ana", "ana@estoque.local", "12345678", PerfisTeste.OPERADOR.getId(), null)))
                .isInstanceOf(ConflitoException.class);
    }

    @Test
    void adminNaoPodeInativarASiMesmo() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        var req = new UsuarioAtualizacaoRequest("Admin", "admin@estoque.local", PerfisTeste.ADMIN.getId(), false, null);
        assertThatThrownBy(() -> service.atualizar(1L, req, 1L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void naoRemoveOUltimoAdminAtivo() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        when(repository.countByPerfilAdminTrueAndAtivoTrue()).thenReturn(1L);
        var req = new UsuarioAtualizacaoRequest("Admin", "admin@estoque.local", PerfisTeste.GERENTE.getId(), true, null);
        assertThatThrownBy(() -> service.atualizar(1L, req, 99L))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("pelo menos um administrador");
    }

    @Test
    void cadaGarcomTemUmLoginSo() {
        Garcom bia = new Garcom("Bia", Turno.NOITE);
        ReflectionTestUtils.setField(bia, "id", 7L);
        Usuario ana = new Usuario("Ana", "ana@estoque.local", PerfisTeste.OPERADOR);
        ReflectionTestUtils.setField(ana, "id", 2L);
        when(garcomRepository.findById(7L)).thenReturn(Optional.of(bia));
        when(repository.findById(2L)).thenReturn(Optional.of(ana));
        var comBia = new UsuarioAtualizacaoRequest("Ana", "ana@estoque.local", PerfisTeste.OPERADOR.getId(), true, 7L);
        assertThat(service.atualizar(2L, comBia, 1L).garcom().nome()).isEqualTo("Bia");

        // Salvar de novo o mesmo usuário não conta como repetido; outro usuário, sim
        when(repository.findByGarcomId(7L)).thenReturn(Optional.of(ana));
        assertThat(service.atualizar(2L, comBia, 1L).garcom().id()).isEqualTo(7L);
        assertThatThrownBy(() -> service.criar(new UsuarioCriacaoRequest("Caio", "caio@estoque.local", "12345678",
                PerfisTeste.OPERADOR.getId(), 7L)))
                .isInstanceOf(ConflitoException.class).hasMessageContaining("Bia já usa o login de Ana");
        verify(keycloak, never()).criar(any(), any(), anyBoolean(), any());

        var semGarcom = new UsuarioAtualizacaoRequest("Ana", "ana@estoque.local", PerfisTeste.OPERADOR.getId(), true, null);
        assertThat(service.atualizar(2L, semGarcom, 1L).garcom()).isNull();
    }

    @Test
    void naoRedefineSenhaDeQuemAindaNaoTemVinculo() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> service.redefinirSenha(1L, "provisoria-1")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void informaQuemUsaVerificacaoEmDuasEtapas() {
        admin.vincularKeycloak("kc-1");
        Usuario semVinculo = new Usuario("Novo", "novo@estoque.local", PerfisTeste.OPERADOR);
        when(repository.findAll()).thenReturn(List.of(admin, semVinculo));
        when(keycloak.comVerificacao()).thenReturn(Set.of("kc-1", "conta-de-fora"));
        assertThat(service.comVerificacao()).containsExactly(1L);
    }

    @Test
    void verificacaoAtivaTrazOAutenticador() {
        admin.vincularKeycloak("kc-1");
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        when(keycloak.autenticadores("kc-1")).thenReturn(List.of("cred-1")).thenReturn(List.of());
        assertThat(service.verificacao(1L).autenticadorId()).isEqualTo("cred-1");
        assertThat(service.verificacao(1L).ativa()).isFalse();
    }

    @Test
    void adminRemoveAVerificacaoDosOutrosMasNaoAPropria() {
        admin.vincularKeycloak("kc-1");
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> service.removerVerificacao(1L, 1L)).isInstanceOf(RegraNegocioException.class);
        verify(keycloak, never()).removerVerificacao(any());
        service.removerVerificacao(1L, 2L);
        verify(keycloak).removerVerificacao("kc-1");
    }

    @Test
    void comecaNoEscuroEGuardaAEscolhaDoUsuario() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        assertThat(service.logado(1L).modoEscuro()).isTrue();
        service.escolherModo(1L, false);
        assertThat(service.logado(1L).modoEscuro()).isFalse();
    }
}
