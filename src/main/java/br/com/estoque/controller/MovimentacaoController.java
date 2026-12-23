package br.com.estoque.controller;

import br.com.estoque.domain.TipoMovimentacao;
import br.com.estoque.dto.MovimentacaoDtos.CancelamentoCompraResponse;
import br.com.estoque.dto.MovimentacaoDtos.CancelarCompraRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoAgrupadaResponse;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoRequest;
import br.com.estoque.dto.MovimentacaoDtos.MovimentacaoResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.MovimentacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/movimentacoes")
@Tag(name = "Movimentações")
public class MovimentacaoController {

    private final MovimentacaoService service;

    public MovimentacaoController(MovimentacaoService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('MOVIMENTACOES_CONSULTAR')")
    @Operation(summary = "Histórico de movimentações (datas no formato AAAA-MM-DD)")
    public PageResponse<MovimentacaoResponse> listar(
            @RequestParam(required = false) Long produtoId,
            @RequestParam(required = false) TipoMovimentacao tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @PageableDefault(size = 20, sort = "dataMovimentacao", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listar(produtoId, tipo, dataInicio, dataFim, pageable);
    }

    @GetMapping("/agrupadas")
    @PreAuthorize("hasAuthority('MOVIMENTACOES_CONSULTAR')")
    @Operation(summary = "Movimentações somadas por dia, produto e tipo, dos dias mais recentes para os mais antigos")
    public PageResponse<MovimentacaoAgrupadaResponse> agrupadas(
            @RequestParam(required = false) Long produtoId,
            @RequestParam(required = false) TipoMovimentacao tipo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @PageableDefault(size = 20) Pageable pageable) {
        return service.listarAgrupadas(produtoId, tipo, dataInicio, dataFim, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('MOVIMENTACOES_CONSULTAR')")
    public MovimentacaoResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MOVIMENTACOES_INCLUIR')")
    @Operation(summary = "Registra ENTRADA, SAIDA ou AJUSTE (no ajuste, 'quantidade' é o novo saldo)")
    public ResponseEntity<MovimentacaoResponse> movimentar(@Valid @RequestBody MovimentacaoRequest req) {
        MovimentacaoResponse mov = service.movimentar(req);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(mov.id()).toUri();
        return ResponseEntity.created(location).body(mov);
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('MOVIMENTACOES_EXCLUIR')")
    @Operation(summary = "Cancela uma compra: tira os itens do estoque e desfaz o custo e o preço do fornecedor")
    public CancelamentoCompraResponse cancelarCompra(@PathVariable Long id,
            @Valid @RequestBody CancelarCompraRequest req, Authentication auth) {
        return service.cancelarCompra(id, req.motivo(), UsuarioLogado.id(auth));
    }
}
