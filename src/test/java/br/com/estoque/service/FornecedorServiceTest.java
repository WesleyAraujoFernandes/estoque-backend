package br.com.estoque.service;

import br.com.estoque.domain.Fornecedor;
import br.com.estoque.dto.FornecedorDtos.FornecedorRequest;
import br.com.estoque.repository.FornecedorRepository;
import br.com.estoque.repository.MovimentacaoRepository;
import br.com.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FornecedorServiceTest {

    @Mock
    private FornecedorRepository fornecedorRepository;
    @Mock
    private ProdutoRepository produtoRepository;
    @Mock
    private MovimentacaoRepository movimentacaoRepository;
    @InjectMocks
    private FornecedorService service;

    @Test
    void gravaONomeDoContato() {
        when(fornecedorRepository.save(any())).then(returnsFirstArg());

        var f = service.criar(new FornecedorRequest("Bebidas SA", null, null, null, " Maria Souza "));

        assertThat(f.nomeContato()).isEqualTo("Maria Souza");
    }

    @Test
    void contatoVazioLimpaOCampo() {
        when(fornecedorRepository.findById(1L))
                .thenReturn(Optional.of(new Fornecedor("Bebidas SA", null, null, null, "Maria Souza")));

        var f = service.atualizar(1L, new FornecedorRequest("Bebidas SA", null, null, null, " "));

        assertThat(f.nomeContato()).isNull();
    }

    @Test
    void comCompraRegistradaSoInativaAoExcluir() {
        var fornecedor = new Fornecedor("Bebidas SA", null, null, null, null);
        when(fornecedorRepository.findById(1L)).thenReturn(Optional.of(fornecedor));
        when(movimentacaoRepository.existsByFornecedorId(1L)).thenReturn(true);

        service.excluir(1L);

        assertThat(fornecedor.isAtivo()).isFalse();
        verify(fornecedorRepository, never()).delete(any());
    }
}
