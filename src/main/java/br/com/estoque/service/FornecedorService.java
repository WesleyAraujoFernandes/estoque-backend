package br.com.estoque.service;

import br.com.estoque.domain.Fornecedor;
import br.com.estoque.dto.FornecedorDtos.FornecedorRequest;
import br.com.estoque.dto.FornecedorDtos.FornecedorResponse;
import br.com.estoque.dto.PageResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.repository.FornecedorRepository;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class FornecedorService {

    private final FornecedorRepository fornecedorRepository;
    private final ProdutoRepository produtoRepository;
    private final MovimentacaoRepository movimentacaoRepository;

    public FornecedorService(FornecedorRepository fornecedorRepository, ProdutoRepository produtoRepository,
            MovimentacaoRepository movimentacaoRepository) {
        this.fornecedorRepository = fornecedorRepository;
        this.produtoRepository = produtoRepository;
        this.movimentacaoRepository = movimentacaoRepository;
    }

    public PageResponse<FornecedorResponse> listar(String nome, Pageable pageable) {
        var page = (nome == null || nome.isBlank())
                ? fornecedorRepository.findAll(pageable)
                : fornecedorRepository.findByNomeContainingIgnoreCase(nome.trim(), pageable);
        return PageResponse.of(page, FornecedorResponse::from);
    }

    public FornecedorResponse buscar(Long id) {
        return FornecedorResponse.from(obter(id));
    }

    @Transactional
    public FornecedorResponse criar(FornecedorRequest req) {
        String cnpj = vazioParaNulo(req.cnpj());
        if (cnpj != null && fornecedorRepository.existsByCnpj(cnpj)) {
            throw new ConflitoException("Já existe um fornecedor com o CNPJ " + cnpj);
        }
        Fornecedor f = new Fornecedor(req.nome().trim(), cnpj, vazioParaNulo(req.email()),
                vazioParaNulo(req.telefone()), vazioParaNulo(req.nomeContato()));
        return FornecedorResponse.from(fornecedorRepository.save(f));
    }

    @Transactional
    public FornecedorResponse atualizar(Long id, FornecedorRequest req) {
        Fornecedor f = obter(id);
        String cnpj = vazioParaNulo(req.cnpj());
        if (cnpj != null && fornecedorRepository.existsByCnpjAndIdNot(cnpj, id)) {
            throw new ConflitoException("Já existe um fornecedor com o CNPJ " + cnpj);
        }
        f.atualizar(req.nome().trim(), cnpj, vazioParaNulo(req.email()), vazioParaNulo(req.telefone()),
                vazioParaNulo(req.nomeContato()));
        return FornecedorResponse.from(f);
    }

    @Transactional
    public FornecedorResponse alterarStatus(Long id, boolean ativo) {
        Fornecedor f = obter(id);
        if (ativo) {
            f.ativar();
        } else {
            f.inativar();
        }
        return FornecedorResponse.from(f);
    }

    /** Exclui se não houver produtos vinculados nem compras registradas; caso contrário apenas inativa. */
    @Transactional
    public void excluir(Long id) {
        Fornecedor f = obter(id);
        if (produtoRepository.existsByFornecedoresFornecedorId(id) || movimentacaoRepository.existsByFornecedorId(id)) {
            f.inativar();
        } else {
            fornecedorRepository.delete(f);
        }
    }

    Fornecedor obter(Long id) {
        return fornecedorRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fornecedor", id));
    }

    private static String vazioParaNulo(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
