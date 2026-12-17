package br.com.estoque.service;

import br.com.estoque.domain.Categoria;
import br.com.estoque.dto.CategoriaDtos.CategoriaRequest;
import br.com.estoque.dto.CategoriaDtos.CategoriaResponse;
import br.com.estoque.exception.ConflitoException;
import br.com.estoque.exception.RecursoNaoEncontradoException;
import br.com.estoque.repository.CategoriaRepository;
import br.com.estoque.repository.ProdutoRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CategoriaService {

    private final CategoriaRepository categoriaRepository;
    private final ProdutoRepository produtoRepository;

    public CategoriaService(CategoriaRepository categoriaRepository, ProdutoRepository produtoRepository) {
        this.categoriaRepository = categoriaRepository;
        this.produtoRepository = produtoRepository;
    }

    public List<CategoriaResponse> listar() {
        return categoriaRepository.findAll(Sort.by("nome")).stream()
                .map(CategoriaResponse::from)
                .toList();
    }

    public CategoriaResponse buscar(Long id) {
        return CategoriaResponse.from(obter(id));
    }

    @Transactional
    public CategoriaResponse criar(CategoriaRequest req) {
        String nome = req.nome().trim();
        if (categoriaRepository.existsByNomeIgnoreCase(nome)) {
            throw new ConflitoException("Já existe uma categoria com o nome '" + nome + "'");
        }
        return CategoriaResponse.from(categoriaRepository.save(new Categoria(nome, req.descricao())));
    }

    @Transactional
    public CategoriaResponse atualizar(Long id, CategoriaRequest req) {
        Categoria categoria = obter(id);
        String nome = req.nome().trim();
        if (categoriaRepository.existsByNomeIgnoreCaseAndIdNot(nome, id)) {
            throw new ConflitoException("Já existe uma categoria com o nome '" + nome + "'");
        }
        categoria.atualizar(nome, req.descricao());
        return CategoriaResponse.from(categoria);
    }

    @Transactional
    public void excluir(Long id) {
        Categoria categoria = obter(id);
        if (produtoRepository.existsByCategoriaId(id)) {
            throw new ConflitoException("Categoria possui produtos vinculados e não pode ser excluída");
        }
        categoriaRepository.delete(categoria);
    }

    Categoria obter(Long id) {
        return categoriaRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Categoria", id));
    }
}
