package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Valor a descontar do garçom. Não é editado nem apagado: se estiver errado, cancela-se e lança-se outro. */
@Entity
@Table(name = "garcom_desconto")
public class GarcomDesconto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "garcom_id", nullable = false, updatable = false)
    private Garcom garcom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private MotivoDesconto motivo;

    @Column(nullable = false, length = 300, updatable = false)
    private String descricao;

    @Column(nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal valor;

    /** Dia em que aconteceu. */
    @Column(nullable = false, updatable = false)
    private LocalDate data;

    @Column(name = "lancado_em", nullable = false, updatable = false)
    private OffsetDateTime lancadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lancado_por_id", updatable = false)
    private Usuario lancadoPor;

    @Column(name = "cancelado_em")
    private OffsetDateTime canceladoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelado_por_id")
    private Usuario canceladoPor;

    protected GarcomDesconto() {
    }

    public GarcomDesconto(Garcom garcom, MotivoDesconto motivo, String descricao, BigDecimal valor, LocalDate data,
                          Usuario lancadoPor) {
        this.garcom = garcom;
        this.motivo = motivo;
        this.descricao = descricao;
        this.valor = valor;
        this.data = data;
        this.lancadoPor = lancadoPor;
        this.lancadoEm = OffsetDateTime.now();
    }

    public void cancelar(Usuario usuario) {
        if (isCancelado()) {
            throw new RegraNegocioException("Este desconto já está cancelado");
        }
        canceladoEm = OffsetDateTime.now();
        canceladoPor = usuario;
    }

    public boolean isCancelado() { return canceladoEm != null; }

    public Long getId() { return id; }
    public Garcom getGarcom() { return garcom; }
    public MotivoDesconto getMotivo() { return motivo; }
    public String getDescricao() { return descricao; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getData() { return data; }
    public OffsetDateTime getLancadoEm() { return lancadoEm; }
    public Usuario getLancadoPor() { return lancadoPor; }
    public OffsetDateTime getCanceladoEm() { return canceladoEm; }
    public Usuario getCanceladoPor() { return canceladoPor; }
}
