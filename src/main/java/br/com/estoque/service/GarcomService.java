package br.com.estoque.service;

import br.com.estoque.domain.Garcom;
import br.com.estoque.domain.GarcomDesconto;
import br.com.estoque.domain.StatusComanda;
import br.com.estoque.domain.Usuario;
import br.com.estoque.dto.GarcomDtos.ComissaoResponse;
import br.com.estoque.dto.GarcomDtos.DescontoRequest;
import br.com.estoque.dto.GarcomDtos.DescontoResponse;
import br.com.estoque.dto.GarcomDtos.ExtratoResponse;
import br.com.estoque.dto.GarcomDtos.GarcomRequest;
import br.com.estoque.dto.GarcomDtos.GarcomResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.exception.RegraNegocioException;
import br.com.estoque.repository.ComandaRepository;
import br.com.estoque.repository.GarcomDescontoRepository;
import br.com.estoque.repository.GarcomRepository;
import br.com.estoque.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

@Service
@Transactional(readOnly = true)
public class GarcomService {

    private static final Sort MAIS_RECENTES = Sort.by(Sort.Direction.DESC, "data", "id");

    private final GarcomRepository garcomRepository;
    private final GarcomDescontoRepository descontoRepository;
    private final ComandaRepository comandaRepository;
    private final UsuarioRepository usuarioRepository;
    private final ZoneId zona;

    public GarcomService(GarcomRepository garcomRepository, GarcomDescontoRepository descontoRepository,
                         ComandaRepository comandaRepository, UsuarioRepository usuarioRepository,
                         @Value("${app.zona:America/Sao_Paulo}") String zona) {
        this.garcomRepository = garcomRepository;
        this.descontoRepository = descontoRepository;
        this.comandaRepository = comandaRepository;
        this.usuarioRepository = usuarioRepository;
        this.zona = ZoneId.of(zona);
    }

    public PageResponse<GarcomResponse> listar(String nome, Pageable pageable) {
        var page = (nome == null || nome.isBlank())
                ? garcomRepository.findAll(pageable)
                : garcomRepository.findByNomeContainingIgnoreCase(nome.trim(), pageable);
        return PageResponse.of(page, GarcomResponse::from);
    }

    public GarcomResponse buscar(Long id) {
        return GarcomResponse.from(obter(id));
    }

    @Transactional
    public GarcomResponse criar(GarcomRequest req) {
        Garcom g = new Garcom(req.nome().trim(), req.turnoPreferencial());
        aplicar(g, req);
        return GarcomResponse.from(garcomRepository.save(g));
    }

    @Transactional
    public GarcomResponse atualizar(Long id, GarcomRequest req) {
        Garcom g = obter(id);
        aplicar(g, req);
        return GarcomResponse.from(g);
    }

    @Transactional
    public GarcomResponse alterarStatus(Long id, boolean ativo) {
        Garcom g = obter(id);
        if (ativo) {
            g.ativar();
        } else {
            g.inativar();
        }
        return GarcomResponse.from(g);
    }

    // ---------- Descontos ----------

    /** Mais recentes primeiro, inclusive os cancelados. */
    public PageResponse<DescontoResponse> listarDescontos(Long garcomId, Pageable pagina) {
        obter(garcomId);
        return PageResponse.of(descontoRepository.findByGarcomId(garcomId,
                PageRequest.of(pagina.getPageNumber(), pagina.getPageSize(), MAIS_RECENTES)), DescontoResponse::from);
    }

    /** Vale também para garçom inativo: o acerto pode ser feito depois da saída. */
    @Transactional
    public DescontoResponse lancarDesconto(Long garcomId, DescontoRequest req, Long usuarioId) {
        Garcom g = obter(garcomId);
        LocalDate hoje = LocalDate.now(zona);
        LocalDate data = req.data() == null ? hoje : req.data();
        if (data.isAfter(hoje)) {
            throw new RegraNegocioException("A data do desconto não pode ser futura");
        }
        return DescontoResponse.from(descontoRepository.save(new GarcomDesconto(g, req.motivo(),
                req.descricao().trim(), req.valor(), data, usuario(usuarioId))));
    }

    @Transactional
    public DescontoResponse cancelarDesconto(Long garcomId, Long descontoId, Long usuarioId) {
        GarcomDesconto d = descontoRepository.findByIdAndGarcomId(descontoId, garcomId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Desconto", descontoId));
        d.cancelar(usuario(usuarioId));
        return DescontoResponse.from(d);
    }

    // ---------- Extrato ----------

    /**
     * Salário fixo vigente no mês + comissões das comandas fechadas - descontos não cancelados do mês.
     * Uma comanda conta no mês do turno em que foi aberta; cancelada depois de fechada, deixa de contar.
     *
     * @param mes null: mês atual
     */
    public ExtratoResponse extrato(Long garcomId, YearMonth mes) {
        Garcom g = obter(garcomId);
        YearMonth atual = YearMonth.now(zona);
        YearMonth m = mes == null ? atual : mes;
        if (m.isAfter(atual)) {
            throw new RegraNegocioException("O extrato não pode ser de um mês futuro");
        }
        var comissoes = comandaRepository.findByGarcomIdAndStatusAndComissaoDataBetweenOrderByComissaoDataAscIdAsc(
                garcomId, StatusComanda.FECHADA, m.atDay(1), m.atEndOfMonth()).stream()
                .map(ComissaoResponse::from).toList();
        var descontos = descontoRepository.findByGarcomIdAndCanceladoEmIsNullAndDataBetweenOrderByDataAscIdAsc(
                garcomId, m.atDay(1), m.atEndOfMonth()).stream()
                .map(DescontoResponse::from).toList();
        return ExtratoResponse.of(m, g.salarioEm(m), comissoes, descontos);
    }

    /** Só o do garçom ligado ao login: quem pede não escolhe de quem é. */
    public ExtratoResponse meuExtrato(Long usuarioId, YearMonth mes) {
        Garcom g = usuario(usuarioId).getGarcom();
        if (g == null) {
            throw new RegraNegocioException("Seu usuário não está ligado a um garçom");
        }
        return extrato(g.getId(), mes);
    }

    // ---------- Apoio ----------

    private void aplicar(Garcom g, GarcomRequest req) {
        g.atualizarDados(req.nome().trim(), req.turnoPreferencial(), req.salarioFixo(), YearMonth.now(zona));
        g.definirDiasEComissoes(req.diasTrabalho(), req.comissaoPadrao(), req.comissoesPorTurno(),
                req.comissoesPorDia());
    }

    private Garcom obter(Long id) {
        return garcomRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Garçom", id));
    }

    private Usuario usuario(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", id));
    }
}
