package br.com.estoque.service;

import br.com.estoque.domain.Acao;
import br.com.estoque.domain.Modulo;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.PerfisTeste;
import br.com.estoque.domain.Permissao;
import br.com.estoque.dto.PerfilDtos.PerfilRequest;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.PerfilRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static br.com.estoque.domain.Acao.ALTERAR;
import static br.com.estoque.domain.Acao.CONSULTAR;
import static br.com.estoque.domain.Acao.INCLUIR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PerfilServiceTest {

    @Mock
    private PerfilRepository repository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private PerfilService service;

    @BeforeEach
    void setUp() {
        service = new PerfilService(repository, usuarioRepository);
    }

    private static PerfilRequest pedido(String nome, Map<Modulo, Set<Acao>> permissoes) {
        return new PerfilRequest(nome, " ", permissoes);
    }

    @Test
    void criaComAsPermissoesMarcadas() {
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        var resp = service.criar(pedido(" Caixa ", Map.of(Modulo.COMANDAS, Set.of(CONSULTAR, INCLUIR),
                Modulo.GARCONS, Set.of())));
        assertThat(resp.nome()).isEqualTo("Caixa");
        assertThat(resp.descricao()).isNull();
        assertThat(resp.permissoes()).isEqualTo(Map.of(Modulo.COMANDAS, Set.of(CONSULTAR, INCLUIR)));
    }

    @Test
    void recusaAcaoSemConsultaOuQueOModuloNaoTem() {
        assertThatThrownBy(() -> service.criar(pedido("Caixa", Map.of(Modulo.PRODUTOS, Set.of(ALTERAR)))))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("Produtos");
        assertThatThrownBy(() -> service.criar(
                pedido("Caixa", Map.of(Modulo.RELATORIO_VENDAS, Set.of(CONSULTAR, ALTERAR)))))
                .isInstanceOf(RegraNegocioException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void recusaNomeRepetido() {
        when(repository.existsByNomeIgnoreCase("gerente")).thenReturn(true);
        assertThatThrownBy(() -> service.criar(pedido("gerente", Map.of()))).isInstanceOf(ConflitoException.class);
    }

    @Test
    void alteraTrocandoAsPermissoes() {
        Perfil caixa = PerfisTeste.com(5L, "Caixa", "COMANDAS_CONSULTAR", "COMANDAS_ALTERAR");
        when(repository.findById(5L)).thenReturn(Optional.of(caixa));
        when(usuarioRepository.countByPerfilId(5L)).thenReturn(2L);
        var resp = service.atualizar(5L, pedido("Caixa 2", Map.of(Modulo.COMANDAS, Set.of(CONSULTAR))));
        assertThat(resp.usuarios()).isEqualTo(2);
        assertThat(caixa.getNome()).isEqualTo("Caixa 2");
        assertThat(caixa.getPermissoes()).containsExactly(new Permissao(Modulo.COMANDAS, CONSULTAR));
    }

    @Test
    void administradorTemTudoENaoMuda() {
        assertThat(PerfisTeste.ADMIN.getPermissoes()).isEqualTo(Permissao.TODAS);
        when(repository.findById(1L)).thenReturn(Optional.of(PerfisTeste.ADMIN));
        assertThatThrownBy(() -> service.atualizar(1L, pedido("Outro", Map.of())))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.excluir(1L)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void soExcluiPerfilSemUsuarios() {
        Perfil caixa = PerfisTeste.com(5L, "Caixa");
        when(repository.findById(5L)).thenReturn(Optional.of(caixa));
        when(usuarioRepository.countByPerfilId(5L)).thenReturn(1L, 0L);
        assertThatThrownBy(() -> service.excluir(5L)).isInstanceOf(ConflitoException.class)
                .hasMessageContaining("1 usuário.");
        verify(repository, never()).delete(any());
        service.excluir(5L);
        verify(repository).delete(caixa);
    }

    @Test
    void listaComAQuantidadeDeUsuarios() {
        when(repository.findAllByOrderByAdminDescNomeAsc())
                .thenReturn(List.of(PerfisTeste.ADMIN, PerfisTeste.OPERADOR));
        when(usuarioRepository.contarPorPerfil()).thenReturn(List.<Object[]>of(new Object[]{3L, 2L}));
        assertThat(service.listar()).extracting(p -> p.usuarios()).containsExactly(0L, 2L);
    }
}
