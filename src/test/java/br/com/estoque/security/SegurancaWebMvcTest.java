package br.com.estoque.security;

import br.com.estoque.config.CorsConfig;
import br.com.estoque.controller.AlertaController;
import br.com.estoque.controller.AuthController;
import br.com.estoque.controller.AvisoEstoqueController;
import br.com.estoque.controller.CategoriaController;
import br.com.estoque.controller.ComandaController;
import br.com.estoque.controller.DashboardController;
import br.com.estoque.controller.FornecedorController;
import br.com.estoque.controller.GarcomController;
import br.com.estoque.controller.MovimentacaoController;
import br.com.estoque.controller.PerfilController;
import br.com.estoque.controller.ProdutoController;
import br.com.estoque.controller.RelatorioController;
import br.com.estoque.controller.UsuarioController;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.PerfisTeste;
import br.com.estoque.domain.Permissao;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.CategoriaDtos.CategoriaResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.service.AlertaService;
import br.com.estoque.service.AvisoEstoqueService;
import br.com.estoque.service.CategoriaService;
import br.com.estoque.service.ComandaService;
import br.com.estoque.service.FornecedorService;
import br.com.estoque.service.GarcomService;
import br.com.estoque.service.MovimentacaoService;
import br.com.estoque.service.PerfilService;
import br.com.estoque.service.ProdutoService;
import br.com.estoque.service.RelatorioService;
import br.com.estoque.service.UsuarioService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testa a cadeia de segurança de verdade (filtros, JWT assinado e @PreAuthorize),
 * com os serviços simulados. Não precisa de banco.
 */
@WebMvcTest(controllers = {AlertaController.class, AuthController.class, AvisoEstoqueController.class,
        CategoriaController.class, ComandaController.class,
        DashboardController.class,
        FornecedorController.class, GarcomController.class, MovimentacaoController.class,
        PerfilController.class, ProdutoController.class, RelatorioController.class,
        UsuarioController.class})
@Import({SecurityConfig.class, CorsConfig.class, UsuarioJwtAuthenticationConverter.class})
@TestPropertySource(properties = {
        "app.cors.allowed-origins=http://localhost:4200",
        "app.keycloak.realm=teste",
        "app.keycloak.url-publica=https://192.168.0.10:8443",
        "app.keycloak.audiencia=estoque-api"
})
class SegurancaWebMvcTest {

    private static final TokensKeycloak KEYCLOAK = new TokensKeycloak();

    @DynamicPropertySource
    static void keycloak(DynamicPropertyRegistry registro) {
        registro.add("app.keycloak.url", KEYCLOAK::url);
    }

    @AfterAll
    static void pararKeycloak() {
        KEYCLOAK.parar();
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rotas;

    @MockitoBean
    private UsuarioRepository usuarioRepository;
    @MockitoBean
    private UsuarioService usuarioService;
    @MockitoBean
    private AlertaService alertaService;
    @MockitoBean
    private CategoriaService categoriaService;
    @MockitoBean
    private ComandaService comandaService;
    @MockitoBean
    private FornecedorService fornecedorService;
    @MockitoBean
    private GarcomService garcomService;
    @MockitoBean
    private AvisoEstoqueService avisoEstoqueService;
    @MockitoBean
    private PerfilService perfilService;
    @MockitoBean
    private ProdutoService produtoService;
    @MockitoBean
    private MovimentacaoService movimentacaoService;
    @MockitoBean
    private RelatorioService relatorioService;

    private Usuario admin;
    private Usuario gerente;
    private Usuario operador;

    @BeforeEach
    void setUp() {
        admin = usuario(1L, "admin@estoque.local", PerfisTeste.ADMIN);
        gerente = usuario(2L, "gerente@estoque.local", PerfisTeste.GERENTE);
        operador = usuario(3L, "operador@estoque.local", PerfisTeste.OPERADOR);
        for (Usuario u : List.of(admin, gerente, operador)) {
            when(usuarioRepository.findById(u.getId())).thenReturn(Optional.of(u));
            u.vincularKeycloak("kc-" + u.getId());
            when(usuarioRepository.findByKeycloakId(u.getKeycloakId())).thenReturn(Optional.of(u));
            when(usuarioRepository.findByEmailIgnoreCase(u.getEmail())).thenReturn(Optional.of(u));
        }
        when(produtoService.listar(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(categoriaService.criar(any())).thenReturn(new CategoriaResponse(10L, "Nova", null, OffsetDateTime.now()));
        when(usuarioService.listar()).thenReturn(List.of());
    }

    private Usuario usuario(Long id, String email, Perfil perfil) {
        Usuario u = new Usuario("Teste", email, perfil);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private String bearer(Usuario u) {
        return "Bearer " + KEYCLOAK.token(u.getKeycloakId());
    }

    // ---------- Autenticação ----------

    @Test
    void semTokenRetorna401() throws Exception {
        mvc.perform(get("/api/produtos"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.title").value("Não autenticado"));
    }

    @Test
    void tokenInvalidoRetorna401() throws Exception {
        mvc.perform(get("/api/produtos").header(HttpHeaders.AUTHORIZATION, "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void usuarioInativadoDepoisDoLoginPerdeOAcesso() throws Exception {
        String token = bearer(operador);
        operador.atualizar(operador.getNome(), operador.getEmail(), operador.getPerfil(), false);
        mvc.perform(get("/api/produtos").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuário inativo."));
    }

    @Test
    void loginAntigoNaoExisteMais() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@estoque.local\",\"senha\":\"admin123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSemIdentificacaoNaoEntra() throws Exception {
        when(usuarioRepository.findByKeycloakId(null)).thenReturn(Optional.of(admin));
        consultarCom(KEYCLOAK.token(null)).andExpect(status().isUnauthorized());
    }

    @Test
    void preflightCorsNaoExigeToken() throws Exception {
        mvc.perform(options("/api/produtos")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    // ---------- Token do Keycloak ----------

    private ResultActions consultarCom(String token) throws Exception {
        return mvc.perform(get("/api/produtos").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @Test
    void tokenDoKeycloakEntraComOPerfilDoSistema() throws Exception {
        consultarCom(KEYCLOAK.token("kc-3")).andExpect(status().isOk());
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, "Bearer " + KEYCLOAK.token("kc-3")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, "Bearer " + KEYCLOAK.token("kc-1")))
                .andExpect(status().isOk());
    }

    @Test
    void tokenDoKeycloakIdentificaOUsuarioDoSistema() throws Exception {
        mvc.perform(post("/api/alertas/descartar")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + KEYCLOAK.token("kc-2"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[1]}"))
                .andExpect(status().isNoContent());
        verify(alertaService).descartar(2L, List.of(1L));
    }

    @Test
    void usuarioInativoNaoEntraComTokenDoKeycloak() throws Exception {
        operador.atualizar(operador.getNome(), operador.getEmail(), operador.getPerfil(), false);
        consultarCom(KEYCLOAK.token("kc-3")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Usuário inativo."));
    }

    @Test
    void contaDoRealmSemCadastroNoSistemaNaoEntra() throws Exception {
        consultarCom(KEYCLOAK.token("outra-conta")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenEmitidoParaOutroSistemaNaoEntra() throws Exception {
        String emissor = KEYCLOAK.url() + "/realms/teste";
        consultarCom(KEYCLOAK.token("kc-1", "account", emissor, Instant.now().plusSeconds(300)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginFeitoPeloEnderecoDaRedeEntra() throws Exception {
        consultarCom(KEYCLOAK.token("kc-1", "estoque-api", "https://192.168.0.10:8443/realms/teste",
                Instant.now().plusSeconds(300))).andExpect(status().isOk());
    }

    @Test
    void tokenDeOutroEmissorNaoEntra() throws Exception {
        for (String emissor : List.of("http://outro/realms/teste", "estoque-backend")) {
            consultarCom(KEYCLOAK.token("kc-1", "estoque-api", emissor, Instant.now().plusSeconds(300)))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void tokenVencidoOuForjadoNaoEntra() throws Exception {
        String emissor = KEYCLOAK.url() + "/realms/teste";
        consultarCom(KEYCLOAK.token("kc-1", "estoque-api", emissor, Instant.now().minusSeconds(120)))
                .andExpect(status().isUnauthorized());
        consultarCom(KEYCLOAK.tokenForjado("kc-1")).andExpect(status().isUnauthorized());
    }

    // ---------- Autorização por perfil ----------

    @Test
    void operadorPodeConsultar() throws Exception {
        mvc.perform(get("/api/produtos").header(HttpHeaders.AUTHORIZATION, bearer(operador)))
                .andExpect(status().isOk());
    }

    @Test
    void operadorNaoPodeCadastrarCategoria() throws Exception {
        mvc.perform(post("/api/categorias").header(HttpHeaders.AUTHORIZATION, bearer(operador))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Nova\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }

    @Test
    void gerentePodeCadastrarCategoria() throws Exception {
        mvc.perform(post("/api/categorias").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Nova\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void operadorNaoAcessaGarcons() throws Exception {
        for (String url : List.of("/api/garcons", "/api/garcons/1", "/api/garcons/1/descontos",
                "/api/garcons/1/extrato?mes=2026-12")) {
            mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(operador)))
                    .andExpect(status().isForbidden());
            mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(gerente)))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void operadorEscolheOGarcomDaComanda() throws Exception {
        mvc.perform(get("/api/comandas/garcons").header(HttpHeaders.AUTHORIZATION, bearer(operador)))
                .andExpect(status().isOk());
        // A falta do garçom é recusada no serviço: só é obrigatório para quem o escolhe
        como(operador, "PUT", "/api/comandas/1", "{\"numero\":1,\"garcomId\":7}").andExpect(status().isOk());
        verify(comandaService).atualizar(eq(1L), any(), eq(true));
    }

    @Test
    void garcomComComissaoAcimaDe100Retorna400() throws Exception {
        mvc.perform(post("/api/garcons").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Ana\",\"turnoPreferencial\":\"NOITE\",\"diasTrabalho\":[\"SEX\"],"
                                + "\"comissoesPorTurno\":{\"NOITE\":101}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soAdminEGerenteCancelamCompraEComMotivo() throws Exception {
        mvc.perform(post("/api/movimentacoes/1/cancelar").header(HttpHeaders.AUTHORIZATION, bearer(operador))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Erro\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/movimentacoes/1/cancelar").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/movimentacoes/1/cancelar").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Erro\"}"))
                .andExpect(status().isOk());
        verify(movimentacaoService).cancelarCompra(1L, "Erro", 2L);
    }

    @Test
    void operadorNaoVeRelatorios() throws Exception {
        for (String url : List.of("/api/relatorios/vendas?dataInicio=2026-12-01&dataFim=2026-12-31",
                "/api/relatorios/produtos-vendidos?dataInicio=2026-12-01&dataFim=2026-12-31",
                "/api/relatorios/estoque",
                "/api/relatorios/compras?dataInicio=2026-12-01&dataFim=2026-12-31",
                "/api/relatorios/cancelamentos?dataInicio=2026-12-01&dataFim=2026-12-31")) {
            mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(operador)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void gerenteVeRelatorios() throws Exception {
        mvc.perform(get("/api/relatorios/estoque").header(HttpHeaders.AUTHORIZATION, bearer(gerente)))
                .andExpect(status().isOk());
    }

    @Test
    void operadorNaoAcessaAlertas() throws Exception {
        for (String url : List.of("/api/alertas", "/api/alertas/pendentes")) {
            mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, bearer(operador)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/alertas/descartar").header(HttpHeaders.AUTHORIZATION, bearer(operador))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[1]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void gerenteDescartaAlertasSoEmSeuNome() throws Exception {
        mvc.perform(get("/api/alertas/pendentes").header(HttpHeaders.AUTHORIZATION, bearer(gerente)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/alertas/descartar").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[1,2]}"))
                .andExpect(status().isNoContent());
        verify(alertaService).descartar(gerente.getId(), List.of(1L, 2L));
    }

    @Test
    void descartarSemIdsRetorna400() throws Exception {
        mvc.perform(post("/api/alertas/descartar").header(HttpHeaders.AUTHORIZATION, bearer(gerente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void gerenteNaoPodeGerenciarUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, bearer(gerente)))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminPodeGerenciarUsuarios() throws Exception {
        mvc.perform(get("/api/usuarios").header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void perfilRebaixadoValeNaHora() throws Exception {
        String token = bearer(gerente);
        gerente.atualizar(gerente.getNome(), gerente.getEmail(), PerfisTeste.OPERADOR, true);
        mvc.perform(post("/api/categorias").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Nova\"}"))
                .andExpect(status().isForbidden());
    }

    // ---------- Permissões por módulo ----------

    private void usarPerfil(String... codigos) {
        operador.atualizar(operador.getNome(), operador.getEmail(), PerfisTeste.com(9L, "Sob medida", codigos), true);
    }

    private ResultActions como(Usuario u, String metodo, String url, String corpo) throws Exception {
        return mvc.perform(request(HttpMethod.valueOf(metodo), url).header(HttpHeaders.AUTHORIZATION, bearer(u))
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    /** Rota nova sem permissão, ou com uma que não existe, não passa daqui. */
    @Test
    void todaRotaExigeUmaPermissaoQueExiste() {
        Set<String> semPermissao = Set.of("AuthController.me", "AuthController.verificacao", "AuthController.escolherModo",
                "AvisoEstoqueController.confirmarPorLink", "GarcomController.meuExtrato");
        Set<String> existentes = Permissao.TODAS.stream().map(Permissao::codigo).collect(Collectors.toSet());
        existentes.add("ADMIN");
        var nossas = rotas.getHandlerMethods().values().stream()
                .filter(m -> m.getBeanType().getPackageName().startsWith("br.com.estoque")).toList();
        assertThat(nossas).hasSizeGreaterThan(60);
        for (var metodo : nossas) {
            String nome = metodo.getBeanType().getSimpleName() + "." + metodo.getMethod().getName();
            PreAuthorize regra = metodo.getMethodAnnotation(PreAuthorize.class);
            if (regra == null) {
                regra = metodo.getBeanType().getAnnotation(PreAuthorize.class);
            }
            if (semPermissao.contains(nome)) {
                assertThat(regra).as(nome).isNull();
                continue;
            }
            assertThat(regra).as(nome).isNotNull();
            var codigos = Pattern.compile("'([^']+)'").matcher(regra.value()).results().map(r -> r.group(1)).toList();
            assertThat(codigos).as(nome).isNotEmpty().allMatch(existentes::contains);
        }
    }

    @Test
    void semPermissaoNenhumaSoEntra() throws Exception {
        usarPerfil();
        como(operador, "GET", "/api/auth/me", "").andExpect(status().isOk());
        for (String url : List.of("/api/produtos", "/api/comandas", "/api/comandas/abertas", "/api/movimentacoes",
                "/api/categorias", "/api/fornecedores", "/api/garcons", "/api/alertas", "/api/dashboard/resumo",
                "/api/avisos-estoque/preferencias", "/api/relatorios/estoque", "/api/perfis", "/api/usuarios")) {
            como(operador, "GET", url, "").andExpect(status().isForbidden());
        }
    }

    @Test
    void qualquerUsuarioEscolheOProprioModo() throws Exception {
        usarPerfil();
        como(operador, "PUT", "/api/auth/modo-escuro", "{\"modoEscuro\":false}").andExpect(status().isNoContent());
        como(operador, "PUT", "/api/auth/modo-escuro", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void soConsultaNaoAltera() throws Exception {
        usarPerfil("PRODUTOS_CONSULTAR", "FORNECEDORES_CONSULTAR", "COMANDAS_CONSULTAR");
        como(operador, "GET", "/api/produtos", "").andExpect(status().isOk());
        como(operador, "GET", "/api/fornecedores", "").andExpect(status().isOk());
        como(operador, "PATCH", "/api/produtos/1/inativar", "").andExpect(status().isForbidden());
        como(operador, "DELETE", "/api/fornecedores/1", "").andExpect(status().isForbidden());
        como(operador, "DELETE", "/api/comandas/1/itens/1", "").andExpect(status().isForbidden());
        como(operador, "POST", "/api/comandas/1/cancelar", "{\"motivo\":\"Erro\"}").andExpect(status().isForbidden());
    }

    @Test
    void cadaAcaoELiberadaSeparadamente() throws Exception {
        usarPerfil("CATEGORIAS_CONSULTAR", "CATEGORIAS_EXCLUIR", "RELATORIO_ESTOQUE_CONSULTAR");
        como(operador, "DELETE", "/api/categorias/1", "").andExpect(status().isNoContent());
        como(operador, "POST", "/api/categorias", "{\"nome\":\"Nova\"}").andExpect(status().isForbidden());
        como(operador, "PUT", "/api/categorias/1", "{\"nome\":\"Nova\"}").andExpect(status().isForbidden());
        como(operador, "GET", "/api/relatorios/estoque", "").andExpect(status().isOk());
        como(operador, "GET", "/api/relatorios/vendas?dataInicio=2026-12-01&dataFim=2026-12-31", "")
                .andExpect(status().isForbidden());
    }

    @Test
    void quemAtendeListaProdutosSemAcessoAoCadastro() throws Exception {
        usarPerfil("COMANDAS_CONSULTAR");
        como(operador, "GET", "/api/produtos", "").andExpect(status().isOk());
        como(operador, "GET", "/api/fornecedores", "").andExpect(status().isForbidden());
    }

    @Test
    void soListaFornecedoresQuemOsEscolheNumFormulario() throws Exception {
        usarPerfil("PRODUTOS_CONSULTAR", "MOVIMENTACOES_CONSULTAR");
        como(operador, "GET", "/api/fornecedores", "").andExpect(status().isForbidden());
        usarPerfil("PRODUTOS_CONSULTAR", "PRODUTOS_ALTERAR");
        como(operador, "GET", "/api/fornecedores", "").andExpect(status().isOk());
        como(operador, "GET", "/api/fornecedores/1", "").andExpect(status().isForbidden());
    }

    @Test
    void estornoDeComandaFechadaDependeDaPermissao() throws Exception {
        String motivo = "{\"motivo\":\"Erro\"}";
        como(operador, "POST", "/api/comandas/1/cancelar", motivo).andExpect(status().isOk());
        verify(comandaService).cancelar(eq(1L), any(), eq(3L), eq(false));
        usarPerfil("COMANDAS_CONSULTAR", "COMANDAS_EXCLUIR");
        como(operador, "POST", "/api/comandas/2/cancelar", motivo).andExpect(status().isOk());
        verify(comandaService).cancelar(eq(2L), any(), eq(3L), eq(true));
    }

    @Test
    void garcomAtendeMasNaoFechaNemEscolheOGarcom() throws Exception {
        operador.atualizar(operador.getNome(), operador.getEmail(), PerfisTeste.GARCOM, true);
        String comanda = "{\"numero\":7,\"garcomId\":9}";
        como(operador, "PUT", "/api/comandas/1", comanda).andExpect(status().isOk());
        verify(comandaService).atualizar(eq(1L), any(), eq(false));
        como(gerente, "PUT", "/api/comandas/1", comanda).andExpect(status().isOk());
        verify(comandaService).atualizar(eq(1L), any(), eq(true));
        como(operador, "POST", "/api/comandas/1/atendimento", "").andExpect(status().isOk());

        como(operador, "POST", "/api/comandas/1/solicitacao-fechamento", "").andExpect(status().isOk());
        verify(comandaService).solicitarFechamento(1L, 3L);
        como(operador, "DELETE", "/api/comandas/1/solicitacao-fechamento", "").andExpect(status().isOk());
        como(operador, "GET", "/api/comandas/solicitacoes-fechamento", "").andExpect(status().isForbidden());
        como(gerente, "GET", "/api/comandas/solicitacoes-fechamento", "").andExpect(status().isOk());

        String pagamento = "\"pagamentos\":[{\"forma\":\"DINHEIRO\",\"valor\":10}]}";
        como(operador, "POST", "/api/comandas/1/fechar", "{\"taxaServico\":true," + pagamento)
                .andExpect(status().isForbidden());
        como(operador, "POST", "/api/comandas/balcao", "{\"itens\":[{\"produtoId\":1,\"quantidade\":1}]," + pagamento)
                .andExpect(status().isForbidden());
        como(operador, "POST", "/api/comandas/1/cancelar", "{\"motivo\":\"Erro\"}").andExpect(status().isForbidden());

        como(operador, "GET", "/api/garcons/meu-extrato?mes=2026-12", "").andExpect(status().isOk());
        verify(garcomService).meuExtrato(3L, java.time.YearMonth.of(2026, 12));
        como(operador, "GET", "/api/garcons/7/extrato", "").andExpect(status().isForbidden());
    }

    @Test
    void soAdminGerenciaPerfis() throws Exception {
        como(gerente, "GET", "/api/perfis", "").andExpect(status().isForbidden());
        como(gerente, "POST", "/api/perfis", "{\"nome\":\"X\",\"permissoes\":{}}").andExpect(status().isForbidden());
        como(gerente, "DELETE", "/api/perfis/2", "").andExpect(status().isForbidden());
        como(admin, "GET", "/api/perfis/modulos", "").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("COMANDAS"))
                .andExpect(jsonPath("$[1].acoes.length()").value(3));
        como(admin, "DELETE", "/api/perfis/2", "").andExpect(status().isNoContent());
    }

    @Test
    void permissaoDesconhecidaRetorna400() throws Exception {
        como(admin, "POST", "/api/perfis", "{\"nome\":\"X\",\"permissoes\":{\"COFRE\":[\"CONSULTAR\"]}}")
                .andExpect(status().isBadRequest());
        como(admin, "POST", "/api/perfis", "{\"nome\":\"X\",\"permissoes\":{\"PRODUTOS\":[\"TUDO\"]}}")
                .andExpect(status().isBadRequest());
    }
}
