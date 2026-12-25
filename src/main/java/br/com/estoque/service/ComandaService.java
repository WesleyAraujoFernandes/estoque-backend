package br.com.estoque.service;

import br.com.estoque.domain.*;
import br.com.estoque.domain.TipoComanda;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.ComandaDtos.*;
import br.com.estoque.dto.ComandaDtos.VendaBalcaoRequest;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.dto.Ref;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ComandaRepository;
import br.com.estoque.repository.GarcomRepository;
import br.com.estoque.repository.ProdutoRepository;
import br.com.estoque.repository.UsuarioRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class ComandaService {

    private final ComandaRepository comandaRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final GarcomRepository garcomRepository;
    private final MovimentacaoService movimentacaoService;
    private final EntityManager entityManager;
    private final ZoneId zona;

    public ComandaService(ComandaRepository comandaRepository, ProdutoRepository produtoRepository,
            UsuarioRepository usuarioRepository, GarcomRepository garcomRepository,
            MovimentacaoService movimentacaoService,
            EntityManager entityManager, @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.comandaRepository = comandaRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.garcomRepository = garcomRepository;
        this.movimentacaoService = movimentacaoService;
        this.entityManager = entityManager;
        this.zona = ZoneId.of(zona);
    }

    /** Garçons ativos, só id e nome: quem atende não vê salário nem comissão dos outros. */
    public List<Ref> listarGarcons() {
        return garcomRepository.findByAtivoTrueOrderByNomeAsc().stream()
                .map(g -> new Ref(g.getId(), g.getNome()))
                .toList();
    }

    public List<ComandaResumo> listarAbertas() {
        return comandaRepository.findByStatusOrderByNumeroAsc(StatusComanda.ABERTA).stream()
                .map(ComandaResumo::deAberta)
                .toList();
    }

    /** Histórico de comandas fechadas e canceladas, filtrando pela data de encerramento. */
    public PageResponse<ComandaResumo> listarEncerradas(StatusComanda status, TipoComanda tipo, Integer numero,
            LocalDate dataInicio, LocalDate dataFim, Pageable pageable) {
        if (status == StatusComanda.ABERTA) {
            throw new RegraNegocioException("Para comandas abertas use /api/comandas/abertas");
        }
        if (dataInicio != null && dataFim != null && dataFim.isBefore(dataInicio)) {
            throw new RegraNegocioException("Data final não pode ser anterior à data inicial");
        }
        Specification<Comanda> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(status != null
                    ? cb.equal(root.get("status"), status)
                    : cb.notEqual(root.get("status"), StatusComanda.ABERTA));
            if (tipo != null) {
                ps.add(cb.equal(root.get("tipo"), tipo));
            }
            if (numero != null) {
                ps.add(cb.equal(root.get("numero"), numero));
            }
            if (dataInicio != null) {
                ps.add(cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("encerradaEm"), inicioDoDia(dataInicio)));
            }
            if (dataFim != null) {
                ps.add(cb.lessThan(root.<OffsetDateTime>get("encerradaEm"), inicioDoDia(dataFim.plusDays(1))));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        return PageResponse.of(comandaRepository.findAll(spec, pageable), ComandaResumo::deEncerrada);
    }

    public ComandaResponse buscar(Long id) {
        return ComandaResponse.from(obter(id));
    }

    /** @param escolheGarcom se false, a comanda sai no nome do garçom ligado ao usuário */
    @Transactional
    public ComandaResponse abrir(ComandaRequest req, Long usuarioId, boolean escolheGarcom) {
        if (comandaRepository.existsByNumeroAndStatus(req.numero(), StatusComanda.ABERTA)) {
            throw new ConflitoException("A comanda " + req.numero() + " já está aberta");
        }
        Comanda c = new Comanda(req.numero(), vazioParaNulo(req.mesa()), vazioParaNulo(req.cliente()),
                vazioParaNulo(req.observacao()),
                garcomAtivo(escolheGarcom ? req.garcomId() : garcomDoUsuario(usuarioId)), usuario(usuarioId));
        return ComandaResponse.from(comandaRepository.saveAndFlush(c));
    }

    /** @param escolheGarcom se false, o garçom da comanda não muda */
    @Transactional
    public ComandaResponse atualizar(Long id, ComandaRequest req, boolean escolheGarcom) {
        Comanda c = obter(id);
        if (c.isAberta() && comandaRepository.existsByNumeroAndStatusAndIdNot(req.numero(), StatusComanda.ABERTA, id)) {
            throw new ConflitoException("A comanda " + req.numero() + " já está aberta");
        }
        // Garçom inativado durante o atendimento continua na comanda; só não pode ser escolhido de novo.
        boolean mantem = !escolheGarcom
                || (c.getGarcom() != null && c.getGarcom().getId().equals(req.garcomId()));
        Garcom garcom = mantem ? c.getGarcom() : garcomAtivo(req.garcomId());
        c.atualizarIdentificacao(req.numero(), vazioParaNulo(req.mesa()), vazioParaNulo(req.cliente()),
                vazioParaNulo(req.observacao()), garcom);
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    /** Visita à mesa sem pedido novo. */
    @Transactional
    public ComandaResponse registrarAtendimento(Long id) {
        Comanda c = obter(id);
        c.registrarAtendimento();
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    public List<SolicitacaoFechamento> listarSolicitacoesFechamento() {
        return comandaRepository
                .findByStatusAndFechamentoSolicitadoEmIsNotNullOrderByFechamentoSolicitadoEmAsc(StatusComanda.ABERTA)
                .stream().map(SolicitacaoFechamento::from).toList();
    }

    @Transactional
    public ComandaResponse solicitarFechamento(Long id, Long usuarioId) {
        Comanda c = obter(id);
        c.solicitarFechamento(usuario(usuarioId));
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    @Transactional
    public ComandaResponse desfazerSolicitacaoFechamento(Long id) {
        Comanda c = obter(id);
        c.desfazerSolicitacaoDeFechamento();
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    @Transactional
    public ComandaResponse lancarItem(Long id, LancarItemRequest req, Long usuarioId) {
        Comanda c = obter(id);
        Produto produto = produtoRepository.findById(req.produtoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", req.produtoId()));
        c.lancarItem(produto, req.quantidade(), vazioParaNulo(req.observacao()), usuario(usuarioId));
        comandaRepository.flush(); // gera o id do item e incrementa a versão
        return ComandaResponse.from(c);
    }

    @Transactional
    public ComandaResponse alterarQuantidadeItem(Long id, Long itemId, AlterarQuantidadeRequest req, Long usuarioId) {
        Comanda c = obter(id);
        c.alterarQuantidadeItem(itemId, req.delta(), usuario(usuarioId));
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    @Transactional
    public ComandaResponse cancelarItem(Long id, Long itemId, Long usuarioId) {
        Comanda c = obter(id);
        c.cancelarItem(itemId, usuario(usuarioId));
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    /**
     * Fecha a comanda e baixa o estoque (uma SAIDA por produto). Se faltar estoque de algum produto,
     * nada é gravado e a mensagem lista todos os que faltam.
     */
    @Transactional
    public ComandaResponse fechar(Long id, FecharComandaRequest req, Long usuarioId) {
        Comanda c = obter(id);
        List<Comanda.Pagamento> pagamentos = req.pagamentos() == null ? List.of()
                : req.pagamentos().stream().map(p -> new Comanda.Pagamento(p.forma(), p.valor())).toList();
        c.fechar(req.taxaServico(), req.desconto(), req.pessoas(), pagamentos, usuario(usuarioId));
        c.registrarComissao(zona);
        baixarEstoque(c);
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    /**
     * Venda de balcão: cria a venda já fechada, com os itens e o pagamento, e baixa o estoque.
     * Tudo ou nada: se faltar estoque, nada é gravado.
     */
    @Transactional
    public ComandaResponse venderBalcao(VendaBalcaoRequest req, Long usuarioId) {
        Usuario vendedor = usuario(usuarioId);
        Comanda c = Comanda.vendaBalcao((int) comandaRepository.proximoNumeroBalcao(),
                vazioParaNulo(req.cliente()), vendedor);
        for (var item : req.itens()) {
            Produto produto = produtoRepository.findById(item.produtoId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", item.produtoId()));
            c.lancarItem(produto, item.quantidade(), null, vendedor);
        }
        List<Comanda.Pagamento> pagamentos = req.pagamentos().stream()
                .map(p -> new Comanda.Pagamento(p.forma(), p.valor())).toList();
        c.fechar(false, req.desconto(), null, pagamentos, vendedor);
        comandaRepository.saveAndFlush(c); // gera o id usado na observação das movimentações
        baixarEstoque(c);
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    /**
     * Baixa o estoque da comanda já fechada: confere todos os produtos (travados) e registra uma
     * SAIDA por produto, gravando nos itens o custo do momento. Se faltar estoque de algum, lança exceção listando todos e nada é gravado.
     */
    private void baixarEstoque(Comanda c) {
        Map<Long, Integer> quantidades = c.quantidadesPorProduto();
        List<Produto> produtos = travarProdutos(quantidades);
        List<String> problemas = new ArrayList<>();
        for (Produto p : produtos) {
            int vendido = quantidades.get(p.getId());
            if (!p.isAtivo()) {
                problemas.add(p.getNome() + " está inativo");
            } else if (p.getQuantidade() < vendido) {
                problemas.add(p.getNome() + " (saldo " + p.getQuantidade() + ", na "
                        + (c.getTipo() == TipoComanda.BALCAO ? "venda " : "comanda ") + vendido + ")");
            }
        }
        if (!problemas.isEmpty()) {
            throw new RegraNegocioException("Não foi possível " + (c.getTipo() == TipoComanda.BALCAO
                    ? "concluir a venda de balcão" : "fechar a comanda " + c.getNumero())
                    + ". Estoque insuficiente ou produto inativo: " + String.join("; ", problemas)
                    + ". Registre a entrada ou ajuste o estoque e tente de novo.");
        }
        c.registrarCustos();
        String observacao = (c.getTipo() == TipoComanda.BALCAO ? "Venda no balcão nº " : "Venda na comanda ")
                + c.getNumero() + " (id " + c.getId() + ")";
        for (Produto p : produtos) {
            movimentacaoService.registrar(p, TipoMovimentacao.SAIDA, quantidades.get(p.getId()), null,
                    c.getDocumento(), observacao);
        }
    }

    /**
     * Cancela a comanda. Aberta: só descarta (o estoque nunca foi baixado).
     * Fechada: desfaz a venda e devolve os itens ao estoque (uma ENTRADA por produto,
     * documento "Estorno comanda N"); exige a permissão de excluir.
     *
     * @param podeEstornar se o usuário logado tem essa permissão
     */
    @Transactional
    public ComandaResponse cancelar(Long id, CancelarComandaRequest req, Long usuarioId, boolean podeEstornar) {
        Comanda c = obter(id);
        boolean estavaFechada = c.getStatus() == StatusComanda.FECHADA;
        if (estavaFechada && !podeEstornar) {
            throw new AccessDeniedException("Seu perfil não pode cancelar uma comanda já fechada");
        }
        c.cancelar(req.motivo(), usuario(usuarioId));

        if (estavaFechada) {
            Map<Long, Integer> quantidades = c.quantidadesPorProduto();
            List<Produto> produtos = travarProdutos(quantidades);
            List<String> inativos = produtos.stream().filter(p -> !p.isAtivo()).map(Produto::getNome).toList();
            if (!inativos.isEmpty()) {
                throw new RegraNegocioException("Não foi possível cancelar a " + c.getDescricao()
                        + ": para devolver ao estoque, ative antes o(s) produto(s) " + String.join(", ", inativos) + ".");
            }
            String documento = "Estorno " + c.getDocumento().toLowerCase();
            String observacao = limitar("Cancelamento da " + c.getDescricao() + " (id " + c.getId() + "): "
                    + req.motivo().trim(), 500);
            for (Produto p : produtos) {
                movimentacaoService.registrar(p, TipoMovimentacao.ENTRADA, quantidades.get(p.getId()), null,
                        documento, observacao);
            }
        }
        comandaRepository.flush();
        return ComandaResponse.from(c);
    }

    /**
     * Trava os produtos (SELECT ... FOR UPDATE) em ordem de id, para evitar deadlock entre
     * fechamentos e estornos simultâneos, e relê o saldo atual de cada um.
     */
    private List<Produto> travarProdutos(Map<Long, Integer> quantidades) {
        List<Produto> produtos = new ArrayList<>();
        for (Long produtoId : quantidades.keySet()) {
            Produto p = produtoRepository.findByIdParaAtualizacao(produtoId)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", produtoId));
            // O produto já foi carregado com a comanda: relê o saldo atual, agora sob a trava.
            entityManager.refresh(p);
            produtos.add(p);
        }
        return produtos;
    }

    private static String limitar(String texto, int max) {
        return texto.length() > max ? texto.substring(0, max) : texto;
    }

    private Comanda obter(Long id) {
        return comandaRepository.findDetalhadaById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comanda", id));
    }

    private Long garcomDoUsuario(Long usuarioId) {
        Garcom g = usuarioRepository.findById(usuarioId).map(Usuario::getGarcom).orElse(null);
        if (g == null) {
            throw new RegraNegocioException(
                    "Seu usuário não está ligado a um garçom. Peça ao administrador para ligar em Cadastros › Usuários");
        }
        return g.getId();
    }

    private Garcom garcomAtivo(Long id) {
        if (id == null) {
            throw new RegraNegocioException("Garçom é obrigatório");
        }
        Garcom g = garcomRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Garçom", id));
        if (!g.isAtivo()) {
            throw new RegraNegocioException("Garçom " + g.getNome() + " está inativo");
        }
        return g;
    }

    private Usuario usuario(Long id) {
        return id == null ? null : usuarioRepository.getReferenceById(id);
    }

    private OffsetDateTime inicioDoDia(LocalDate data) {
        return data.atStartOfDay(zona).toOffsetDateTime();
    }

    private static String vazioParaNulo(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
