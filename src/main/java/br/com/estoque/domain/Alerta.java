package br.com.estoque.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.OffsetDateTime;

/**
 * Alerta de estoque de um produto, mostrado no login de ADMIN e GERENTE.
 * <p>
 * Existe um por produto. Fecha quando o saldo volta a ficar longe do mínimo (ou o produto é inativado) e
 * reabre, como alerta novo, se o saldo baixar outra vez.
 * <p>
 * Grava só as colunas alteradas: configurar o alerta não pode desfazer a importância que uma venda
 * simultânea acabou de gravar, nem o contrário.
 */
@Entity
@DynamicUpdate
@Table(name = "alerta")
public class Alerta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false, updatable = false)
    private Produto produto;

    /** Atual, se aberto; a última que teve, se encerrado. */
    @Convert(converter = ImportanciaAlertaConverter.class)
    @Column(nullable = false)
    private ImportanciaAlerta importancia;

    @Column(nullable = false)
    private boolean ativo = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private PeriodicidadeAlerta periodicidade = PeriodicidadeAlerta.A_CADA_LOGIN;

    @Column(name = "criado_em", nullable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "encerrado_em")
    private OffsetDateTime encerradoEm;

    protected Alerta() {
    }

    public Alerta(Produto produto, ImportanciaAlerta importancia, OffsetDateTime agora) {
        this.produto = produto;
        this.importancia = importancia;
        this.criadoEm = agora;
    }

    /**
     * Ajusta o alerta à situação atual do produto.
     *
     * @param nova importância atual, ou null se o produto não está mais em alerta
     * @return true se ele deve voltar a aparecer até para quem já descartou (reabriu ou ficou mais grave)
     */
    public boolean atualizar(ImportanciaAlerta nova, OffsetDateTime agora) {
        if (nova == null) {
            if (isAberto()) {
                encerradoEm = agora;
            }
            return false;
        }
        boolean reaparece = !isAberto() || nova.maiorQue(importancia);
        if (!isAberto()) {
            criadoEm = agora;
            encerradoEm = null;
        }
        importancia = nova;
        return reaparece;
    }

    public void configurar(boolean ativo, PeriodicidadeAlerta periodicidade) {
        this.ativo = ativo;
        this.periodicidade = periodicidade;
    }

    public boolean isAberto() { return encerradoEm == null; }

    public Long getId() { return id; }
    public Produto getProduto() { return produto; }
    public ImportanciaAlerta getImportancia() { return importancia; }
    public boolean isAtivo() { return ativo; }
    public PeriodicidadeAlerta getPeriodicidade() { return periodicidade; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
    public OffsetDateTime getEncerradoEm() { return encerradoEm; }
}
