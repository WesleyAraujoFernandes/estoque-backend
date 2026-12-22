package br.com.estoque.domain;

import br.com.estoque.exception.RegraNegocioException;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.*;

/**
 * Garçom. A comissão padrão pode ser trocada por turno e por dia da semana; quando os dois têm
 * porcentagem própria, vale a maior.
 */
@Entity
@Table(name = "garcom")
public class Garcom {

    public static final BigDecimal COMISSAO_PADRAO = new BigDecimal("10.00");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(name = "turno_preferencial", nullable = false, length = 10)
    private Turno turnoPreferencial;

    @Column(name = "comissao_padrao", nullable = false, precision = 5, scale = 2)
    private BigDecimal comissaoPadrao = COMISSAO_PADRAO;

    /** Mensal, além da comissão; null se recebe só comissão. */
    @Column(name = "salario_fixo", precision = 12, scale = 2)
    private BigDecimal salarioFixo;

    /** Salário vigente a partir de cada mês (dia 1º), para reajustes não mudarem extratos passados. */
    @ElementCollection
    @CollectionTable(name = "garcom_salario", joinColumns = @JoinColumn(name = "garcom_id"))
    @MapKeyColumn(name = "mes")
    @Column(name = "valor", nullable = false, precision = 12, scale = 2)
    private Map<LocalDate, BigDecimal> salariosPorMes = new HashMap<>();

    @ElementCollection
    @CollectionTable(name = "garcom_dia_trabalho", joinColumns = @JoinColumn(name = "garcom_id"))
    @Column(name = "dia", nullable = false, length = 3)
    @Enumerated(EnumType.STRING)
    @BatchSize(size = 100)
    private Set<DiaSemana> diasTrabalho = new HashSet<>();

    /** Só os turnos com porcentagem própria. */
    @ElementCollection
    @CollectionTable(name = "garcom_comissao_turno", joinColumns = @JoinColumn(name = "garcom_id"))
    @MapKeyColumn(name = "turno", length = 10)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "percentual", nullable = false, precision = 5, scale = 2)
    @BatchSize(size = 100)
    private Map<Turno, BigDecimal> comissoesPorTurno = new HashMap<>();

    /** Só os dias com porcentagem própria (sempre dias de trabalho). */
    @ElementCollection
    @CollectionTable(name = "garcom_comissao_dia", joinColumns = @JoinColumn(name = "garcom_id"))
    @MapKeyColumn(name = "dia", length = 3)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "percentual", nullable = false, precision = 5, scale = 2)
    @BatchSize(size = 100)
    private Map<DiaSemana, BigDecimal> comissoesPorDia = new HashMap<>();

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    protected Garcom() {
    }

    public Garcom(String nome, Turno turnoPreferencial) {
        this.nome = nome;
        this.turnoPreferencial = turnoPreferencial;
    }

    @PrePersist
    void prePersist() {
        criadoEm = OffsetDateTime.now();
    }

    /** @param mes mês atual: o salário vale a partir dele; os meses anteriores não mudam */
    public void atualizarDados(String nome, Turno turnoPreferencial, BigDecimal salarioFixo, YearMonth mes) {
        this.nome = nome;
        this.turnoPreferencial = turnoPreferencial;
        this.salarioFixo = salarioFixo;
        BigDecimal valor = salarioFixo == null ? BigDecimal.ZERO : salarioFixo;
        if (salariosPorMes.isEmpty() || salarioEm(mes).compareTo(valor) != 0) {
            salariosPorMes.put(mes.atDay(1), valor);
        }
    }

    /** Salário que valia no mês; zero se recebia só comissão ou ainda não estava cadastrado. */
    public BigDecimal salarioEm(YearMonth mes) {
        return salariosPorMes.entrySet().stream()
                .filter(e -> !e.getKey().isAfter(mes.atDay(1)))
                .max(Map.Entry.comparingByKey())
                .map(Map.Entry::getValue)
                .orElse(BigDecimal.ZERO);
    }

    /**
     * @param padrao   null usa 10%
     * @param porTurno porcentagens próprias de turnos (null: nenhuma)
     * @param porDia   porcentagens próprias de dias (null: nenhuma); só de dias trabalhados
     */
    public void definirDiasEComissoes(Set<DiaSemana> dias, BigDecimal padrao, Map<Turno, BigDecimal> porTurno,
                                      Map<DiaSemana, BigDecimal> porDia) {
        if (dias == null || dias.isEmpty()) {
            throw new RegraNegocioException("Informe ao menos um dia de trabalho");
        }
        Map<DiaSemana, BigDecimal> doDia = porDia == null ? Map.of() : porDia;
        if (!dias.containsAll(doDia.keySet())) {
            throw new RegraNegocioException("Só é possível definir comissão para os dias em que o garçom trabalha");
        }
        comissaoPadrao = padrao == null ? COMISSAO_PADRAO : padrao;
        diasTrabalho.retainAll(dias);
        diasTrabalho.addAll(dias);
        comissoesPorTurno.clear();
        if (porTurno != null) {
            comissoesPorTurno.putAll(porTurno);
        }
        comissoesPorDia.clear();
        comissoesPorDia.putAll(doDia);
    }

    /** Porcentagem do turno e do dia: a maior das duas; sem nenhuma própria, a padrão. */
    public BigDecimal comissaoEm(TurnoTrabalho t) {
        BigDecimal doTurno = comissoesPorTurno.get(t.turno());
        BigDecimal doDia = comissoesPorDia.get(t.dia());
        if (doTurno == null && doDia == null) {
            return comissaoPadrao;
        }
        if (doTurno == null) {
            return doDia;
        }
        return doDia == null ? doTurno : doTurno.max(doDia);
    }

    public void inativar() { this.ativo = false; }
    public void ativar() { this.ativo = true; }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public Turno getTurnoPreferencial() { return turnoPreferencial; }
    public BigDecimal getComissaoPadrao() { return comissaoPadrao; }
    public BigDecimal getSalarioFixo() { return salarioFixo; }
    public Set<DiaSemana> getDiasTrabalho() { return Collections.unmodifiableSet(diasTrabalho); }
    public Map<Turno, BigDecimal> getComissoesPorTurno() { return Collections.unmodifiableMap(comissoesPorTurno); }
    public Map<DiaSemana, BigDecimal> getComissoesPorDia() { return Collections.unmodifiableMap(comissoesPorDia); }
    public boolean isAtivo() { return ativo; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
}
