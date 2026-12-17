package br.com.estoque.controller;

import br.com.estoque.dto.DashboardResumo;
import br.com.estoque.service.ProdutoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Qualquer usuário logado. */
@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard")
public class DashboardController {

    private final ProdutoService produtoService;

    public DashboardController(ProdutoService produtoService) {
        this.produtoService = produtoService;
    }

    @GetMapping("/resumo")
    public DashboardResumo resumo() {
        return produtoService.resumo();
    }
}
