package br.com.estoque.security;

import br.com.estoque.config.CorsConfig;
import br.com.estoque.controller.AlertaController;
import br.com.estoque.controller.AuthController;
import br.com.estoque.controller.CategoriaController;
import br.com.estoque.controller.ComandaController;
import br.com.estoque.controller.DashboardController;
import br.com.estoque.controller.FornecedorController;
import br.com.estoque.controller.GarcomController;
import br.com.estoque.controller.MovimentacaoController;
import br.com.estoque.controller.ProdutoController;
import br.com.estoque.controller.RelatorioController;
import br.com.estoque.controller.UsuarioController;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.CategoriaDtos.CategoriaResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.repository.UsuarioRepository;
import br.com.estoque.service.AlertaService;
import br.com.estoque.service.CategoriaService;
import br.com.estoque.service.ComandaService;
import br.com.estoque.service.FornecedorService;
import br.com.estoque.service.GarcomService;
import br.com.estoque.service.MovimentacaoService;
import br.com.estoque.service.ProdutoService;
import br.com.estoque.service.RelatorioService;
import br.com.estoque.service.UsuarioService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testa a cadeia de segurança de verdade (filtros, JWT assinado e @PreAuthorize),
 * com os serviços simulados. Não precisa de banco.
 */
@WebMvcTest(controllers = {AlertaController.class, AuthController.class, CategoriaController.class, ComandaController.class,
        DashboardController.class,
        FornecedorController.class, GarcomController.class, MovimentacaoController.class, ProdutoController.class, RelatorioController.class,
        UsuarioController.class})
@Import({SecurityConfig.class, CorsConfig.class, JwtService.class, UsuarioDetailsService.class,
        UsuarioJwtAuthenticationConverter.class})
@TestPropertySource(properties = {
        "app.jwt.secret=chave-de-teste-com-mais-de-32-caracteres-123456",
        "app.jwt.expiracao-minutos=60",
        "app.jwt.emissor=estoque-backend",
        "app.cors.allowed-origins=http://localhost:4200",
        "app.keycloak.realm=teste",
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
    private JwtService jwtService;
    @Autowired
    private PasswordEncoder passwordEncoder;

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
        admin = usuario(1L, "admin@estoque.local", Perfil.ADMIN);
        gerente = usuario(2L, "gerente@estoque.local", Perfil.GERENTE);
        operador = usuario(3L, "operador@estoque.local", Perfil.OPERADOR);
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
        Usuario u = new Usuario("Teste", email, passwordEncoder.encode("senha-correta"), perfil);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private String bearer(Usuario u) {
        return "Bearer " + jwtService.gerar(u).token();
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
    void loginComSenhaCorretaDevolveToken() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"gerente@estoque.local\",\"senha\":\"senha-correta\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.usuario.perfil").value("GERENTE"))
                .andExpect(jsonPath("$.usuario.senha").doesNotExist());
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"gerente@estoque.local\",\"senha\":\"errada\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));
    }

    @Test
    void loginComEmailInexistenteRetorna401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ninguem@estoque.local\",\"senha\":\"qualquer\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("E-mail ou senha inválidos."));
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
        mvc.perform(post("/api/comandas").header(HttpHeaders.AUTHORIZATION, bearer(operador))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"numero\":1}"))
                .andExpect(status().isBadRequest());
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
    void operadorNaoVeRelatorios() throws Exception {
        for (String url : List.of("/api/relatorios/vendas?dataInicio=2026-12-01&dataFim=2026-12-31",
                "/api/relatorios/produtos-vendidos?dataInicio=2026-12-01&dataFim=2026-12-31",
                "/api/relatorios/estoque",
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
        gerente.atualizar(gerente.getNome(), gerente.getEmail(), Perfil.OPERADOR, true);
        mvc.perform(post("/api/categorias").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nome\":\"Nova\"}"))
                .andExpect(status().isForbidden());
    }
}
