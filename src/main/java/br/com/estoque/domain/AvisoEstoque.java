package br.com.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * Aviso de estoque baixo de um usuário (ADMIN/GERENTE): canais, periodicidade e o estado do aviso.
 * <p>
 * Regra: enquanto houver produto no estoque mínimo ou abaixo que o usuário ainda não confirmou, o aviso
 * é repetido na periodicidade escolhida. Ao confirmar, os produtos avisados param de gerar aviso; um
 * produto volta a avisar só se sair da situação (ser reposto) e cair de novo.
 * <p>
 * Os conjuntos são imutáveis e trocados inteiros a cada mudança, para o Hibernate perceber a alteração.
 */
@Entity
@Table(name = "aviso_estoque")
public class AvisoEstoque {

    public static final int INTERVALO_PADRAO_HORAS = 4;
    public static final LocalTime HORARIO_PADRAO = LocalTime.of(8, 0);

    @Id
    @Column(name = "usuario_id")
    private Long usuarioId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false)
    private boolean ativo;

    @Convert(converter = CanaisAvisoConverter.class)
    @Column(nullable = false, length = 50)
    private Set<CanalAviso> canais = Collections.unmodifiableSet(EnumSet.of(CanalAviso.EMAIL));

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ModoAviso modo = ModoAviso.INTERVALO;

    /** Número de WhatsApp, só dígitos com o código do país (ex.: 5511987654321). */
    @Column(length = 15)
    private String whatsapp;

    @Column(name = "intervalo_horas")
    private Integer intervaloHoras = INTERVALO_PADRAO_HORAS;

    private LocalTime horario = HORARIO_PADRAO;

    @Column(name = "periodo_desde")
    private OffsetDateTime periodoDesde;

    @Column(name = "livre_em")
    private OffsetDateTime livreEm;

    @Column(name = "ultimo_envio_em")
    private OffsetDateTime ultimoEnvioEm;

    @Column(name = "ultimo_erro", length = 300)
    private String ultimoErro;

    @Convert(converter = ConjuntoIdsConverter.class)
    @Column(name = "produtos_notificados", nullable = false)
    private Set<Long> produtosNotificados = Set.of();

    @Convert(converter = ConjuntoIdsConverter.class)
    @Column(name = "produtos_confirmados", nullable = false)
    private Set<Long> produtosConfirmados = Set.of();

    @Column(name = "token_confirmacao", length = 64)
    private String token;

    @Column(name = "confirmado_em")
    private OffsetDateTime confirmadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    protected AvisoEstoque() {
    }

    public AvisoEstoque(Usuario usuario) {
        this.usuario = usuario;
    }

    @PrePersist
    @PreUpdate
    void carimbar() {
        atualizadoEm = OffsetDateTime.now();
    }

    // ------------------------------------------------------------------ configuração

    /**
     * Grava a configuração. Ligar o aviso, ou mudar a periodicidade, reinicia a contagem: no intervalo
     * o primeiro aviso sai na próxima verificação; no diário, no próximo horário.
     */
    public void configurar(boolean ativo, Set<CanalAviso> canais, ModoAviso modo, Integer intervaloHoras,
                           LocalTime horario, OffsetDateTime agora) {
        boolean ligou = ativo && !this.ativo;
        boolean mudouPeriodo = this.modo != modo
                || (modo == ModoAviso.INTERVALO && !intervaloHoras.equals(this.intervaloHoras))
                || (modo == ModoAviso.DIARIO && !horario.equals(this.horario));

        this.ativo = ativo;
        this.canais = Collections.unmodifiableSet(EnumSet.copyOf(canais.isEmpty() ? Set.of(CanalAviso.EMAIL) : canais));
        this.modo = modo;
        if (intervaloHoras != null) {
            this.intervaloHoras = intervaloHoras;
        }
        if (horario != null) {
            this.horario = horario.withSecond(0).withNano(0);
        }
        if (ligou || mudouPeriodo) {
            periodoDesde = agora;
            livreEm = null;
            ultimoEnvioEm = null;
        }
    }

    public void definirWhatsapp(String whatsapp) {
        this.whatsapp = whatsapp;
    }

    // ------------------------------------------------------------------ verificação

    /**
     * Ajusta o estado aos produtos que estão hoje no mínimo ou abaixo: quem foi reposto sai das listas
     * (e volta a avisar se cair de novo).
     */
    public void sincronizar(Set<Long> abaixoDoMinimo) {
        if (!abaixoDoMinimo.containsAll(produtosConfirmados)) {
            produtosConfirmados = intersecao(produtosConfirmados, abaixoDoMinimo);
        }
        if (!abaixoDoMinimo.containsAll(produtosNotificados)) {
            produtosNotificados = intersecao(produtosNotificados, abaixoDoMinimo);
        }
        if (produtosNotificados.isEmpty() && token != null) {
            token = null;
        }
    }

    /** Produtos no mínimo ou abaixo que o usuário ainda não confirmou. */
    public Set<Long> pendentes(Set<Long> abaixoDoMinimo) {
        Set<Long> pendentes = new TreeSet<>(abaixoDoMinimo);
        pendentes.removeAll(produtosConfirmados);
        return pendentes;
    }

    /** Nada a avisar nesta verificação (marca para o modo diário não avisar fora do horário). */
    public void registrarLivre(OffsetDateTime agora) {
        if (modo == ModoAviso.DIARIO) {
            livreEm = agora;
        }
    }

    /** Já chegou a hora de avisar (supondo que haja pendência)? */
    public boolean devido(OffsetDateTime agora, ZoneId zona) {
        OffsetDateTime proximo = proximoEnvio(agora, zona);
        return proximo != null && !proximo.isAfter(agora);
    }

    /**
     * Quando sai o próximo aviso, se houver pendência. Intervalo: N horas depois do último envio (ou já,
     * se ainda não enviou). Diário: o horário do dia, se ainda não foi avisado depois dele.
     */
    public OffsetDateTime proximoEnvio(OffsetDateTime agora, ZoneId zona) {
        if (!ativo) {
            return null;
        }
        if (modo == ModoAviso.INTERVALO) {
            return ultimoEnvioEm == null ? agora : ultimoEnvioEm.plusHours(intervaloHoras);
        }
        ZonedDateTime local = agora.atZoneSameInstant(zona);
        ZonedDateTime horarioDeHoje = local.toLocalDate().atTime(horario).atZone(zona);
        ZonedDateTime ultimoHorario = local.isBefore(horarioDeHoje) ? horarioDeHoje.minusDays(1) : horarioDeHoje;
        OffsetDateTime referencia = maisRecente(ultimoEnvioEm, livreEm, periodoDesde);
        if (referencia == null || referencia.isBefore(ultimoHorario.toOffsetDateTime())) {
            return ultimoHorario.toOffsetDateTime();
        }
        return ultimoHorario.plusDays(1).toOffsetDateTime();
    }

    /** Envio feito: guarda o que foi avisado e o link de confirmação usado. */
    public void registrarEnvio(Set<Long> avisados, String token, OffsetDateTime agora) {
        this.produtosNotificados = Collections.unmodifiableSet(new TreeSet<>(avisados));
        this.token = token;
        this.ultimoEnvioEm = agora;
        this.ultimoErro = null;
    }

    /** Envio falhou: tenta de novo só na próxima janela, para não insistir a cada minuto. */
    public void registrarFalha(String erro, OffsetDateTime agora) {
        this.ultimoEnvioEm = agora;
        this.ultimoErro = limitar(erro == null ? "Falha no envio" : erro);
    }

    /** Envio feito por algum canal, mas outro falhou: guarda o erro sem contar como falha geral. */
    public void anotarErro(String erro) {
        this.ultimoErro = erro == null ? null : limitar(erro);
    }

    private static String limitar(String erro) {
        return erro.length() > 300 ? erro.substring(0, 300) : erro;
    }

    // ------------------------------------------------------------------ confirmação

    /** Confirma o recebimento do aviso em aberto: os produtos avisados param de gerar aviso. */
    public int confirmar(OffsetDateTime agora) {
        int quantidade = produtosNotificados.size();
        Set<Long> confirmados = new TreeSet<>(produtosConfirmados);
        confirmados.addAll(produtosNotificados);
        produtosConfirmados = Collections.unmodifiableSet(confirmados);
        produtosNotificados = Set.of();
        token = null;
        confirmadoEm = agora;
        return quantidade;
    }

    public boolean aguardandoConfirmacao() {
        return !produtosNotificados.isEmpty();
    }

    // ------------------------------------------------------------------ apoio

    private static Set<Long> intersecao(Set<Long> a, Collection<Long> b) {
        Set<Long> r = new TreeSet<>(a);
        r.retainAll(b);
        return Collections.unmodifiableSet(r);
    }

    private static OffsetDateTime maisRecente(OffsetDateTime... datas) {
        OffsetDateTime r = null;
        for (OffsetDateTime d : datas) {
            if (d != null && (r == null || d.isAfter(r))) {
                r = d;
            }
        }
        return r;
    }

    public Long getUsuarioId() { return usuarioId; }
    public Usuario getUsuario() { return usuario; }
    public boolean isAtivo() { return ativo; }
    public Set<CanalAviso> getCanais() { return canais; }
    public ModoAviso getModo() { return modo; }
    public String getWhatsapp() { return whatsapp; }
    public Integer getIntervaloHoras() { return intervaloHoras; }
    public LocalTime getHorario() { return horario; }
    public OffsetDateTime getUltimoEnvioEm() { return ultimoEnvioEm; }
    public String getUltimoErro() { return ultimoErro; }
    public Set<Long> getProdutosNotificados() { return produtosNotificados; }
    public Set<Long> getProdutosConfirmados() { return produtosConfirmados; }
    public String getToken() { return token; }
    public OffsetDateTime getConfirmadoEm() { return confirmadoEm; }
}
