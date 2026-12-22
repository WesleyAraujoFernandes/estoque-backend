package br.com.estoque.controller;

import br.com.estoque.domain.StatusComanda;
import br.com.estoque.domain.TipoComanda;
import br.com.estoque.dto.ComandaDtos.*;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.dto.Ref;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.ComandaService;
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
import java.util.List;

/**
 * Comandas de atendimento. Qualquer perfil (ADMIN, GERENTE e OPERADOR) consulta, abre, lança itens,
 * fecha e cancela comandas abertas. O estoque só é baixado no fechamento. Cancelar uma comanda já
 * fechada (devolvendo os itens ao estoque) é só para ADMIN e GERENTE.
 */
@RestController
@RequestMapping("/api/comandas")
@Tag(name = "Comandas")
@PreAuthorize("hasAnyRole('ADMIN', 'GERENTE', 'OPERADOR')")
public class ComandaController {

    private final ComandaService service;

    public ComandaController(ComandaService service) {
        this.service = service;
    }

    @GetMapping("/garcons")
    @Operation(summary = "Garçons ativos (id e nome), para escolher quem atende a mesa")
    public List<Ref> garcons() {
        return service.listarGarcons();
    }

    @GetMapping("/abertas")
    @Operation(summary = "Comandas abertas, por número, com subtotal atual")
    public List<ComandaResumo> abertas() {
        return service.listarAbertas();
    }

    @GetMapping
    @Operation(summary = "Histórico de comandas fechadas e canceladas (datas de encerramento, AAAA-MM-DD)")
    public PageResponse<ComandaResumo> encerradas(
            @RequestParam(required = false) StatusComanda status,
            @RequestParam(required = false) TipoComanda tipo,
            @RequestParam(required = false) Integer numero,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @PageableDefault(size = 20, sort = "encerradaEm", direction = Sort.Direction.DESC) Pageable pageable) {
        return service.listarEncerradas(status, tipo, numero, dataInicio, dataFim, pageable);
    }

    @GetMapping("/{id}")
    public ComandaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping("/balcao")
    @Operation(summary = "Venda de balcão: itens e pagamento de uma vez; já sai fechada e baixa o estoque")
    public ResponseEntity<ComandaResponse> venderBalcao(@Valid @RequestBody VendaBalcaoRequest req,
            Authentication auth) {
        ComandaResponse venda = service.venderBalcao(req, UsuarioLogado.id(auth));
        var location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/comandas/{id}").buildAndExpand(venda.id()).toUri();
        return ResponseEntity.created(location).body(venda);
    }

    @PostMapping
    @Operation(summary = "Abre uma comanda (409 se já houver uma aberta com o mesmo número)")
    public ResponseEntity<ComandaResponse> abrir(@Valid @RequestBody ComandaRequest req, Authentication auth) {
        ComandaResponse criada = service.abrir(req, UsuarioLogado.id(auth));
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(criada.id()).toUri();
        return ResponseEntity.created(location).body(criada);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Altera número, mesa, cliente, garçom ou observação de uma comanda aberta")
    public ComandaResponse atualizar(@PathVariable Long id, @Valid @RequestBody ComandaRequest req) {
        return service.atualizar(id, req);
    }

    @PostMapping("/{id}/itens")
    @Operation(summary = "Lança um item (preço de venda atual do produto)")
    public ComandaResponse lancarItem(@PathVariable Long id, @Valid @RequestBody LancarItemRequest req,
            Authentication auth) {
        return service.lancarItem(id, req, UsuarioLogado.id(auth));
    }

    @PostMapping("/{id}/itens/{itemId}/quantidade")
    @Operation(summary = "Botões + e −: soma delta à quantidade do item (chegando a zero, o item é cancelado)")
    public ComandaResponse alterarQuantidadeItem(@PathVariable Long id, @PathVariable Long itemId,
            @Valid @RequestBody AlterarQuantidadeRequest req, Authentication auth) {
        return service.alterarQuantidadeItem(id, itemId, req, UsuarioLogado.id(auth));
    }

    @DeleteMapping("/{id}/itens/{itemId}")
    @Operation(summary = "Cancela um item da comanda aberta (fica registrado no histórico)")
    public ComandaResponse cancelarItem(@PathVariable Long id, @PathVariable Long itemId, Authentication auth) {
        return service.cancelarItem(id, itemId, UsuarioLogado.id(auth));
    }

    @PostMapping("/{id}/fechar")
    @Operation(summary = "Fecha a comanda: confere pagamentos e baixa o estoque")
    public ComandaResponse fechar(@PathVariable Long id, @Valid @RequestBody FecharComandaRequest req,
            Authentication auth) {
        return service.fechar(id, req, UsuarioLogado.id(auth));
    }

    @PostMapping("/{id}/cancelar")
    @Operation(summary = "Cancela a comanda. Aberta: sem cobrança e sem mexer no estoque. "
            + "Fechada (só ADMIN e GERENTE): desfaz a venda e devolve os itens ao estoque")
    public ComandaResponse cancelar(@PathVariable Long id, @Valid @RequestBody CancelarComandaRequest req,
            Authentication auth) {
        boolean podeEstornar = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_GERENTE".equals(a.getAuthority()));
        return service.cancelar(id, req, UsuarioLogado.id(auth), podeEstornar);
    }
}
