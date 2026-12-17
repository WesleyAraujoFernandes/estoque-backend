package br.com.estoque.service;

import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.UsuarioDtos.UsuarioAtualizacaoRequest;
import br.com.estoque.dto.UsuarioDtos.UsuarioCriacaoRequest;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    @Mock
    private UsuarioRepository repository;

    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private UsuarioService service;
    private Usuario admin;

    @BeforeEach
    void setUp() {
        service = new UsuarioService(repository, encoder);
        admin = new Usuario("Admin", "admin@estoque.local", encoder.encode("senha-atual"), Perfil.ADMIN);
        ReflectionTestUtils.setField(admin, "id", 1L);
    }

    @Test
    void criaComSenhaCriptografadaEEmailMinusculo() {
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var resp = service.criar(new UsuarioCriacaoRequest("Ana", " Ana@Estoque.Local ", "12345678", Perfil.OPERADOR));
        assertThat(resp.email()).isEqualTo("ana@estoque.local");
    }

    @Test
    void recusaEmailDuplicado() {
        when(repository.existsByEmailIgnoreCase("ana@estoque.local")).thenReturn(true);
        assertThatThrownBy(() -> service.criar(
                new UsuarioCriacaoRequest("Ana", "ana@estoque.local", "12345678", Perfil.OPERADOR)))
                .isInstanceOf(ConflitoException.class);
    }

    @Test
    void adminNaoPodeInativarASiMesmo() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        var req = new UsuarioAtualizacaoRequest("Admin", "admin@estoque.local", Perfil.ADMIN, false);
        assertThatThrownBy(() -> service.atualizar(1L, req, 1L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void naoRemoveOUltimoAdminAtivo() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        when(repository.countByPerfilAndAtivoTrue(Perfil.ADMIN)).thenReturn(1L);
        var req = new UsuarioAtualizacaoRequest("Admin", "admin@estoque.local", Perfil.GERENTE, true);
        assertThatThrownBy(() -> service.atualizar(1L, req, 99L))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("pelo menos um ADMIN");
    }

    @Test
    void trocaDeSenhaExigeASenhaAtual() {
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> service.alterarMinhaSenha(1L, "errada", "nova-senha-123"))
                .isInstanceOf(RegraNegocioException.class);

        service.alterarMinhaSenha(1L, "senha-atual", "nova-senha-123");
        assertThat(encoder.matches("nova-senha-123", admin.getSenha())).isTrue();
    }
}
