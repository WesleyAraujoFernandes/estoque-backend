package br.com.estoque.service;

import br.com.estoque.domain.AvisoEstoque;
import br.com.estoque.domain.CanalAviso;
import br.com.estoque.domain.ModoAviso;
import br.com.estoque.domain.Perfil;
import br.com.estoque.domain.Produto;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.AvisoEstoqueDtos.AvisoPendente;
import br.com.estoque.dto.AvisoEstoqueDtos.ConfirmacaoResponse;
import br.com.estoque.dto.AvisoEstoqueDtos.PreferenciaRequest;
import br.com.estoque.dto.AvisoEstoqueDtos.PreferenciaResponse;
import br.com.estoque.dto.AvisoEstoqueDtos.ProdutoAvisado;
import br.com.estoque.dto.AvisoEstoqueDtos.TesteResponse;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.AvisoEstoqueRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Avisos de estoque baixo para ADMIN e GERENTE: configuração de cada usuário, verificação periódica
 * (chamada pelo AgendadorAvisoEstoque), envio e confirmação de recebimento.
 */
@Service
public class AvisoEstoqueService {

    private static final Logger log = LoggerFactory.getLogger(AvisoEstoqueService.class);

    /** Perfis que podem receber o aviso. */
    public static final List<Perfil> PERFIS = List.of(Perfil.ADMIN, Perfil.GERENTE);
    /** Canais que o servidor já sabe enviar. */
    public static final Set<CanalAviso> CANAIS_DISPONIVEIS = EnumSet.of(CanalAviso.EMAIL);
    /** Máximo de produtos listados no corpo da mensagem. */
    static final int MAX_LINHAS = 40;

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final AvisoEstoqueRepository avisoRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EnvioEmail envioEmail;
    private final TransactionTemplate transacao;
    private final ZoneId zona;
    private final String urlFrontend;
    private final SecureRandom random = new SecureRandom();

    public AvisoEstoqueService(AvisoEstoqueRepository avisoRepository, ProdutoRepository produtoRepository,
                               UsuarioRepository usuarioRepository, EnvioEmail envioEmail,
                               TransactionTemplate transacao,
                               @Value("${app.zona}") String zona,
                               @Value("${app.url-frontend}") String urlFrontend) {
        this.avisoRepository = avisoRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.envioEmail = envioEmail;
        this.transacao = transacao;
        this.zona = ZoneId.of(zona);
        this.urlFrontend = urlFrontend.replaceAll("/+$", "");
    }

    // =================================================================== configuração

    @Transactional(readOnly = true)
    public PreferenciaResponse preferencias(Long usuarioId) {
        Usuario usuario = usuario(usuarioId);
        AvisoEstoque aviso = avisoRepository.findById(usuarioId).orElseGet(() -> new AvisoEstoque(usuario));
        return resposta(aviso, usuario);
    }

    @Transactional
    public PreferenciaResponse salvar(Long usuarioId, PreferenciaRequest req) {
        validar(req);
        Usuario usuario = usuario(usuarioId);
        AvisoEstoque aviso = avisoRepository.buscarParaAtualizacao(usuarioId)
                .orElseGet(() -> new AvisoEstoque(usuario));
        aviso.configurar(req.ativo(), req.canais(), req.modo(), req.intervaloHoras(), req.horario(),
                OffsetDateTime.now());
        aviso = avisoRepository.save(aviso);
        return resposta(aviso, usuario);
    }

    /** Manda agora uma mensagem de teste para o próprio usuário (não mexe no estado do aviso). */
    @Transactional(readOnly = true)
    public TesteResponse enviarTeste(Long usuarioId) {
        Usuario usuario = usuario(usuarioId);
        List<Produto> abaixo = abaixoDoMinimo();
        StringBuilder texto = new StringBuilder()
                .append("Olá, ").append(primeiroNome(usuario)).append(".\n\n")
                .append("Este é um teste do aviso de estoque baixo do StockOnYou. Se você recebeu, está tudo certo.\n\n");
        if (abaixo.isEmpty()) {
            texto.append("Agora nenhum produto está no estoque mínimo ou abaixo.\n");
        } else {
            texto.append("Situação agora:\n\n");
            listarProdutos(texto, abaixo);
        }
        texto.append("\nConfigurar os avisos: ").append(urlFrontend).append("/conta/avisos\n\n— StockOnYou\n");
        try {
            boolean entregue = envioEmail.enviar(usuario.getEmail(), "StockOnYou: teste do aviso de estoque baixo",
                    texto.toString());
            return entregue
                    ? new TesteResponse(true, "E-mail de teste enviado para " + usuario.getEmail() + ".")
                    : new TesteResponse(false, "O servidor ainda não tem e-mail (SMTP) configurado: a mensagem "
                            + "foi só registrada no log do backend.");
        } catch (RuntimeException e) {
            log.warn("Falha no e-mail de teste para o usuário {}", usuarioId, e);
            return new TesteResponse(false, "Não foi possível enviar: " + e.getMessage());
        }
    }

    private void validar(PreferenciaRequest req) {
        if (req.ativo() && req.canais().isEmpty()) {
            throw new RegraNegocioException("Escolha ao menos um canal para receber o aviso.");
        }
        for (CanalAviso canal : req.canais()) {
            if (!CANAIS_DISPONIVEIS.contains(canal)) {
                throw new RegraNegocioException("O envio por " + nomeCanal(canal) + " ainda não está disponível.");
            }
        }
        if (req.modo() == ModoAviso.INTERVALO && req.intervaloHoras() == null) {
            throw new RegraNegocioException("Informe de quantas em quantas horas quer receber o aviso.");
        }
        if (req.modo() == ModoAviso.DIARIO && req.horario() == null) {
            throw new RegraNegocioException("Informe o horário do aviso diário.");
        }
    }

    private PreferenciaResponse resposta(AvisoEstoque aviso, Usuario usuario) {
        Set<Long> abaixo = idsAbaixoDoMinimo();
        OffsetDateTime agora = OffsetDateTime.now();
        int aguardando = (int) aviso.getProdutosNotificados().stream().filter(abaixo::contains).count();
        return new PreferenciaResponse(aviso.isAtivo(), aviso.getCanais(), aviso.getModo(),
                aviso.getIntervaloHoras(), aviso.getHorario(), usuario.getEmail(), CANAIS_DISPONIVEIS,
                envioEmail.configurado(), aviso.getUltimoEnvioEm(), aviso.getUltimoErro(),
                aviso.proximoEnvio(agora, zona), aviso.pendentes(abaixo).size(), aguardando);
    }

    // =================================================================== confirmação

    /** Aviso enviado e ainda não confirmado, com os produtos que continuam no mínimo ou abaixo. */
    @Transactional(readOnly = true)
    public AvisoPendente pendente(Long usuarioId) {
        AvisoEstoque aviso = avisoRepository.findById(usuarioId).orElse(null);
        if (aviso == null || !aviso.aguardandoConfirmacao()) {
            return new AvisoPendente(null, List.of());
        }
        Set<Long> notificados = aviso.getProdutosNotificados();
        List<ProdutoAvisado> produtos = abaixoDoMinimo().stream()
                .filter(p -> notificados.contains(p.getId()))
                .map(p -> new ProdutoAvisado(p.getId(), p.getNome(), p.getQuantidade(), p.getEstoqueMinimo()))
                .toList();
        return new AvisoPendente(produtos.isEmpty() ? null : aviso.getUltimoEnvioEm(), produtos);
    }

    /** Confirmação feita dentro do sistema. @return quantos produtos foram confirmados */
    @Transactional
    public int confirmar(Long usuarioId) {
        return avisoRepository.buscarParaAtualizacao(usuarioId)
                .map(a -> a.confirmar(OffsetDateTime.now()))
                .orElse(0);
    }

    /** Confirmação pelo link da mensagem (sem login). */
    @Transactional
    public ConfirmacaoResponse confirmarPorLink(String token) {
        AvisoEstoque aviso = avisoRepository.buscarPorTokenParaAtualizacao(token.trim())
                .orElseThrow(() -> new RegraNegocioException("Este link de confirmação já foi usado ou não vale "
                        + "mais. Se ainda houver aviso pendente, confirme pelo sistema."));
        int produtos = aviso.confirmar(OffsetDateTime.now());
        return new ConfirmacaoResponse(primeiroNome(aviso.getUsuario()), produtos);
    }

    // =================================================================== verificação periódica

    /**
     * Confere todos os usuários com aviso ligado e envia para quem tem produto pendente e chegou a hora.
     * Cada usuário é tratado na sua própria transação: a falha de um não impede os outros.
     *
     * @return quantos avisos foram enviados
     */
    public int verificar() {
        OffsetDateTime agora = OffsetDateTime.now();
        List<Produto> abaixo = abaixoDoMinimo();
        Set<Long> ids = abaixo.stream().map(Produto::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        int enviados = 0;
        for (Long usuarioId : avisoRepository.idsComAvisoLigado(PERFIS)) {
            try {
                if (Boolean.TRUE.equals(transacao.execute(s -> processar(usuarioId, abaixo, ids, agora)))) {
                    enviados++;
                }
            } catch (RuntimeException e) {
                log.warn("Falha ao verificar o aviso de estoque do usuário {}", usuarioId, e);
            }
        }
        return enviados;
    }

    boolean processar(Long usuarioId, List<Produto> abaixo, Set<Long> ids, OffsetDateTime agora) {
        AvisoEstoque aviso = avisoRepository.buscarParaAtualizacao(usuarioId).orElse(null);
        if (aviso == null || !aviso.isAtivo()) {
            return false;
        }
        aviso.sincronizar(ids);
        Set<Long> pendentes = aviso.pendentes(ids);
        if (pendentes.isEmpty()) {
            aviso.registrarLivre(agora);
            return false;
        }
        if (!aviso.devido(agora, zona)) {
            return false;
        }
        List<Produto> produtos = abaixo.stream().filter(p -> pendentes.contains(p.getId())).toList();
        String token = aviso.getToken() != null ? aviso.getToken() : novoToken();
        Usuario usuario = aviso.getUsuario();
        try {
            if (aviso.getCanais().contains(CanalAviso.EMAIL)) {
                envioEmail.enviar(usuario.getEmail(), assunto(produtos.size()), texto(usuario, aviso, produtos, token));
            }
            aviso.registrarEnvio(pendentes, token, agora);
            return true;
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar o aviso de estoque para {}", usuario.getEmail(), e);
            aviso.registrarFalha(e.getMessage(), agora);
            return false;
        }
    }

    // =================================================================== mensagem

    static String assunto(int produtos) {
        return produtos == 1
                ? "StockOnYou: 1 produto no estoque mínimo ou abaixo"
                : "StockOnYou: " + produtos + " produtos no estoque mínimo ou abaixo";
    }

    String texto(Usuario usuario, AvisoEstoque aviso, List<Produto> produtos, String token) {
        StringBuilder t = new StringBuilder()
                .append("Olá, ").append(primeiroNome(usuario)).append(".\n\n")
                .append(produtos.size() == 1 ? "1 produto está" : produtos.size() + " produtos estão")
                .append(" no estoque mínimo ou abaixo:\n\n");
        listarProdutos(t, produtos);
        t.append("\nCONFIRME QUE RECEBEU este aviso pelo link abaixo. Depois disso ele para, e você só é ")
                .append("avisado de novo se outro produto ficar abaixo do mínimo:\n")
                .append(urlFrontend).append("/confirmar-aviso?token=").append(token).append("\n\n")
                .append("Ver os produtos a repor: ").append(urlFrontend).append("/cadastros/produtos?repor=1\n\n")
                .append("Enquanto não for confirmado, este aviso se repete ").append(periodicidade(aviso))
                .append(". Para mudar: ").append(urlFrontend).append("/conta/avisos\n\n")
                .append("— StockOnYou\n");
        return t.toString();
    }

    private static void listarProdutos(StringBuilder t, List<Produto> produtos) {
        produtos.stream().limit(MAX_LINHAS).forEach(p -> {
            t.append("  • ").append(p.getNome()).append(": ")
                    .append(p.getQuantidade() <= 0 ? "SEM ESTOQUE" : "saldo " + p.getQuantidade())
                    .append(" (mínimo ").append(p.getEstoqueMinimo()).append(")");
            if (p.getSugestaoReposicao() != null) {
                t.append(" · repor ").append(p.getSugestaoReposicao());
            }
            t.append('\n');
        });
        if (produtos.size() > MAX_LINHAS) {
            t.append("  … e mais ").append(produtos.size() - MAX_LINHAS).append(" produto(s).\n");
        }
    }

    static String periodicidade(AvisoEstoque aviso) {
        if (aviso.getModo() == ModoAviso.DIARIO) {
            return "todo dia às " + aviso.getHorario().format(HORA);
        }
        return aviso.getIntervaloHoras() == 1 ? "a cada 1 hora" : "a cada " + aviso.getIntervaloHoras() + " horas";
    }

    // =================================================================== apoio

    private List<Produto> abaixoDoMinimo() {
        return produtoRepository.findParaReposicao().stream().sorted(ProdutoService.ORDEM_REPOSICAO).toList();
    }

    private Set<Long> idsAbaixoDoMinimo() {
        return produtoRepository.findParaReposicao().stream().map(Produto::getId).collect(Collectors.toSet());
    }

    private Usuario usuario(Long id) {
        return usuarioRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }

    private String novoToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String primeiroNome(Usuario usuario) {
        String nome = usuario.getNome() == null ? "" : usuario.getNome().trim();
        int espaco = nome.indexOf(' ');
        return espaco > 0 ? nome.substring(0, espaco) : nome;
    }

    private static String nomeCanal(CanalAviso canal) {
        return switch (canal) {
            case EMAIL -> "e-mail";
            case SMS -> "SMS";
            case WHATSAPP -> "WhatsApp";
        };
    }
}
