package br.com.estoque.domain;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

@Entity
@Table(name = "usuario")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, length = 150)
    private String email;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "perfil_id", nullable = false)
    private Perfil perfil;

    /** Garçom que usa este login; nulo para os demais usuários. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "garcom_id")
    private Garcom garcom;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    /** Id no Keycloak, que faz o login (claim "sub" do token). Nulo até o vínculo ser criado. */
    @Column(name = "keycloak_id", length = 36)
    private String keycloakId;

    /** Aparência escolhida no interruptor da tela; vale em qualquer aparelho em que ele entrar. */
    @Column(name = "modo_escuro", nullable = false)
    private boolean modoEscuro = true;

    protected Usuario() {
    }

    public Usuario(String nome, String email, Perfil perfil) {
        this.nome = nome;
        this.email = email;
        this.perfil = perfil;
    }

    @PrePersist
    void prePersist() {
        criadoEm = OffsetDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void preUpdate() {
        atualizadoEm = OffsetDateTime.now();
    }

    public void atualizar(String nome, String email, Perfil perfil, boolean ativo) {
        this.nome = nome;
        this.email = email;
        this.perfil = perfil;
        this.ativo = ativo;
    }

    public void vincularKeycloak(String keycloakId) {
        this.keycloakId = keycloakId;
    }

    public void ligarGarcom(Garcom garcom) {
        this.garcom = garcom;
    }

    public void escolherModo(boolean escuro) {
        this.modoEscuro = escuro;
    }

    public boolean isAdminAtivo() {
        return ativo && perfil.isAdmin();
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    public Perfil getPerfil() { return perfil; }
    public Garcom getGarcom() { return garcom; }
    public boolean isAtivo() { return ativo; }
    public boolean isModoEscuro() { return modoEscuro; }
    public String getKeycloakId() { return keycloakId; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
    public OffsetDateTime getAtualizadoEm() { return atualizadoEm; }
}
