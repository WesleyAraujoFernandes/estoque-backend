package br.com.estoque.service;

import br.com.estoque.domain.AvisoEstoque;
import br.com.estoque.domain.CanalAviso;
import br.com.estoque.domain.ModoAviso;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.domain.UnidadeMedida;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.AvisoEstoqueDtos.PreferenciaRequest;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.AvisoEstoqueRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvisoEstoqueServiceTest {

    @Mock
    private AvisoEstoqueRepository avisoRepository;
    @Mock
    private ProdutoRepository produtoRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private EnvioEmail envioEmail;
    @Mock
    private EnvioWhatsApp envioWhatsApp;
    @Mock
    private TransactionTemplate transacao;

    private AvisoEstoqueService service;
    private AvisoEstoque aviso;
    private Produto suco;
    private Produto refri;

    @BeforeEach
    void setUp() {
        service = new AvisoEstoqueService(avisoRepository, produtoRepository, usuarioRepository, envioEmail,
                envioWhatsApp, transacao, "America/Sao_Paulo", "http://loja.exemplo/");
        Usuario ana = new Usuario("Ana Souza", "ana@loja.com", "h", Perfil.ADMIN);
        ReflectionTestUtils.setField(ana, "id", 7L);
        aviso = new AvisoEstoque(ana);
        aviso.configurar(true, Set.of(CanalAviso.EMAIL), ModoAviso.INTERVALO, 2, null, OffsetDateTime.now().minusDays(1));
        suco = produto(1L, "Suco de laranja", 0, 5);
        refri = produto(2L, "Refrigerante", 3, 5);
    }

    @Test
    void enviaQuandoHaPendenciaENaHoraEGuardaOLink() {
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));
        OffsetDateTime agora = OffsetDateTime.now();

        boolean enviou = service.processar(7L, List.of(suco, refri), Set.of(1L, 2L), agora);

        assertThat(enviou).isTrue();
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(envioEmail).enviar(eq("ana@loja.com"), eq("StockOnYou: 2 produtos no estoque mínimo ou abaixo"),
                texto.capture());
        assertThat(texto.getValue())
                .contains("Olá, Ana.")
                .contains("Suco de laranja: SEM ESTOQUE (mínimo 5)")
                .contains("Refrigerante: saldo 3 (mínimo 5)")
                .contains("http://loja.exemplo/confirmar-aviso?token=" + aviso.getToken())
                .contains("a cada 2 horas");
        assertThat(aviso.getToken()).isNotBlank();
        assertThat(aviso.getProdutosNotificados()).containsExactly(1L, 2L);

        // Dentro do intervalo não repete; o link continua o mesmo
        String token = aviso.getToken();
        assertThat(service.processar(7L, List.of(suco, refri), Set.of(1L, 2L), agora.plusHours(1))).isFalse();
        assertThat(service.processar(7L, List.of(suco, refri), Set.of(1L, 2L), agora.plusHours(2))).isTrue();
        assertThat(aviso.getToken()).isEqualTo(token);
    }

    @Test
    void depoisDeConfirmarNaoEnviaMais() {
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));
        OffsetDateTime agora = OffsetDateTime.now();
        service.processar(7L, List.of(suco), Set.of(1L), agora);
        when(avisoRepository.buscarPorTokenParaAtualizacao(aviso.getToken())).thenReturn(Optional.of(aviso));

        var confirmacao = service.confirmarPorLink(aviso.getToken());

        assertThat(confirmacao.nome()).isEqualTo("Ana");
        assertThat(confirmacao.produtos()).isEqualTo(1);
        assertThat(service.processar(7L, List.of(suco), Set.of(1L), agora.plusDays(1))).isFalse();
        verify(envioEmail, org.mockito.Mockito.times(1)).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void falhaNoEnvioFicaRegistradaENaoMarcaComoAvisado() {
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));
        when(envioEmail.enviar(anyString(), anyString(), anyString()))
                .thenThrow(new MailSendException("Connection refused"));

        boolean enviou = service.processar(7L, List.of(suco), Set.of(1L), OffsetDateTime.now());

        assertThat(enviou).isFalse();
        assertThat(aviso.getUltimoErro()).contains("Connection refused");
        assertThat(aviso.getProdutosNotificados()).isEmpty();
    }

    @Test
    void semPendenciaNaoEnvia() {
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));
        assertThat(service.processar(7L, List.of(), Set.of(), OffsetDateTime.now())).isFalse();
        verify(envioEmail, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void linkInvalidoEhRecusado() {
        when(avisoRepository.buscarPorTokenParaAtualizacao("xyz")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.confirmarPorLink("xyz"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já foi usado");
    }

    @Test
    void canalAindaNaoDisponivelEhRecusado() {
        var req = new PreferenciaRequest(true, Set.of(CanalAviso.SMS), ModoAviso.INTERVALO, 2, null, null);
        assertThatThrownBy(() -> service.salvar(7L, req))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("SMS ainda não está disponível");
        verify(avisoRepository, never()).save(any());
    }

    @Test
    void whatsappExigeNumero() {
        var req = new PreferenciaRequest(true, Set.of(CanalAviso.WHATSAPP), ModoAviso.INTERVALO, 2, null, " ");
        assertThatThrownBy(() -> service.salvar(7L, req))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("número de WhatsApp");
        verify(avisoRepository, never()).save(any());
    }

    @Test
    void normalizaONumeroDeWhatsapp() {
        assertThat(AvisoEstoqueService.normalizarWhatsapp("(11) 98765-4321")).isEqualTo("5511987654321");
        assertThat(AvisoEstoqueService.normalizarWhatsapp("+55 21 3333-4444")).isEqualTo("552133334444");
        assertThat(AvisoEstoqueService.normalizarWhatsapp("+1 415 555 0100")).isEqualTo("14155550100");
        assertThat(AvisoEstoqueService.normalizarWhatsapp("5511987654321")).isEqualTo("5511987654321");
        assertThat(AvisoEstoqueService.normalizarWhatsapp("")).isNull();
        assertThatThrownBy(() -> AvisoEstoqueService.normalizarWhatsapp("98765-4321"))
                .isInstanceOf(RegraNegocioException.class);
        assertThat(AvisoEstoqueService.formatarWhatsapp("5511987654321")).isEqualTo("+55 (11) 98765-4321");
    }

    @Test
    void enviaPeloWhatsappComOsParametrosDoModelo() {
        aviso.configurar(true, Set.of(CanalAviso.WHATSAPP), ModoAviso.INTERVALO, 2, null, OffsetDateTime.now());
        aviso.definirWhatsapp("5511987654321");
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));

        assertThat(service.processar(7L, List.of(suco, refri), Set.of(1L, 2L), OffsetDateTime.now())).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> parametros = ArgumentCaptor.forClass(List.class);
        verify(envioWhatsApp).enviar(eq("5511987654321"), parametros.capture());
        assertThat(parametros.getValue()).containsExactly(
                "Ana",
                "2 produtos",
                "Suco de laranja sem estoque (mín. 5); Refrigerante com 3 (mín. 5)",
                "http://loja.exemplo/confirmar-aviso?token=" + aviso.getToken());
        verify(envioEmail, never()).enviar(anyString(), anyString(), anyString());
    }

    @Test
    void falhaEmUmCanalNaoImpedeOOutro() {
        aviso.configurar(true, Set.of(CanalAviso.EMAIL, CanalAviso.WHATSAPP), ModoAviso.INTERVALO, 2, null,
                OffsetDateTime.now());
        aviso.definirWhatsapp("5511987654321");
        when(avisoRepository.buscarParaAtualizacao(7L)).thenReturn(Optional.of(aviso));
        when(envioWhatsApp.enviar(anyString(), any())).thenThrow(new IllegalStateException("Template não existe"));

        boolean enviou = service.processar(7L, List.of(suco), Set.of(1L), OffsetDateTime.now());

        assertThat(enviou).isTrue();
        assertThat(aviso.getProdutosNotificados()).containsExactly(1L);
        assertThat(aviso.getUltimoErro()).isEqualTo("WhatsApp: Template não existe");
        verify(envioEmail).enviar(eq("ana@loja.com"), anyString(), anyString());
    }

    @Test
    void listaDoWhatsappLongaEhCortada() {
        List<Produto> muitos = new java.util.ArrayList<>();
        for (long i = 1; i <= 60; i++) {
            muitos.add(produto(i, "Produto com um nome bem comprido número " + i, 1, 5));
        }
        String lista = AvisoEstoqueService.listaWhatsapp(muitos);
        assertThat(lista.length()).isLessThanOrEqualTo(AvisoEstoqueService.MAX_LISTA_WHATSAPP + 20);
        assertThat(lista).doesNotContain("\n").endsWith(" e mais " + (60 - lista.split("; ").length));
    }

    @Test
    void diarioSemHorarioEhRecusado() {
        var req = new PreferenciaRequest(true, Set.of(CanalAviso.EMAIL), ModoAviso.DIARIO, null, null, null);
        assertThatThrownBy(() -> service.salvar(7L, req))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("horário");
    }

    private static Produto produto(Long id, String nome, int saldo, int minimo) {
        Produto p = new Produto("SKU-" + id, nome);
        p.atualizarDados("SKU-" + id, nome, null, UnidadeMedida.UN, BigDecimal.ONE, BigDecimal.TEN,
                minimo, null, null);
        if (saldo > 0) {
            p.aplicarMovimentacao(TipoMovimentacao.ENTRADA, saldo);
        }
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}
