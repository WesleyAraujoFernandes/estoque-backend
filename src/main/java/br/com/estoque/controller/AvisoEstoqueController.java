package br.com.estoque.controller;

import br.com.estoque.domain.CanalAviso;
import br.com.estoque.dto.AvisoEstoqueDtos.AvisoPendente;
import br.com.estoque.dto.AvisoEstoqueDtos.ConfirmacaoLinkRequest;
import br.com.estoque.dto.AvisoEstoqueDtos.ConfirmacaoResponse;
import br.com.estoque.dto.AvisoEstoqueDtos.PreferenciaRequest;
import br.com.estoque.dto.AvisoEstoqueDtos.PreferenciaResponse;
import br.com.estoque.dto.AvisoEstoqueDtos.TesteResponse;
import br.com.estoque.security.UsuarioLogado;
import br.com.estoque.service.AvisoEstoqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Avisos de estoque baixo: quem consulta os alertas configura e confirma os seus.
 * A confirmação pelo link da mensagem é pública (o token é a credencial).
 */
@RestController
@RequestMapping("/api/avisos-estoque")
@Tag(name = "Avisos de estoque baixo")
public class AvisoEstoqueController {

    private final AvisoEstoqueService service;

    public AvisoEstoqueController(AvisoEstoqueService service) {
        this.service = service;
    }

    @GetMapping("/preferencias")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    public PreferenciaResponse preferencias(Authentication authentication) {
        return service.preferencias(UsuarioLogado.id(authentication));
    }

    @PutMapping("/preferencias")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    public PreferenciaResponse salvar(@Valid @RequestBody PreferenciaRequest req, Authentication authentication) {
        return service.salvar(UsuarioLogado.id(authentication), req);
    }

    @PostMapping("/preferencias/teste")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @Operation(summary = "Envia agora uma mensagem de teste para o próprio usuário")
    public TesteResponse teste(@RequestParam(defaultValue = "EMAIL") CanalAviso canal,
                               Authentication authentication) {
        return service.enviarTeste(UsuarioLogado.id(authentication), canal);
    }

    @GetMapping("/pendente")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @Operation(summary = "Aviso enviado e ainda não confirmado pelo usuário logado")
    public AvisoPendente pendente(Authentication authentication) {
        return service.pendente(UsuarioLogado.id(authentication));
    }

    @PostMapping("/confirmar")
    @PreAuthorize("hasAuthority('ALERTAS_CONSULTAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Confirma o recebimento do aviso (dentro do sistema)")
    public void confirmar(Authentication authentication) {
        service.confirmar(UsuarioLogado.id(authentication));
    }

    @PostMapping("/confirmar-link")
    @Operation(summary = "Confirma o recebimento pelo link da mensagem (sem login)")
    public ConfirmacaoResponse confirmarPorLink(@Valid @RequestBody ConfirmacaoLinkRequest req) {
        return service.confirmarPorLink(req.token());
    }
}
