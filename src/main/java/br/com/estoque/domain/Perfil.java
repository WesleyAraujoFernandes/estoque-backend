package br.com.estoque.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Perfil de acesso: o que os usuários dele podem fazer em cada módulo. */
@Entity
@Table(name = "perfil")
public class Perfil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String nome;

    @Column(length = 200)
    private String descricao;

    /** Acesso total. Existe um só, criado na migração, e não pode ser alterado nem excluído. */
    @Column(nullable = false, updatable = false)
    private boolean admin;

    @ElementCollection
    @CollectionTable(name = "perfil_permissao", joinColumns = @JoinColumn(name = "perfil_id"))
    private Set<Permissao> permissoes = new HashSet<>();

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    protected Perfil() {
    }

    public Perfil(String nome, String descricao, Set<Permissao> permissoes) {
        atualizar(nome, descricao, permissoes);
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

    public void atualizar(String nome, String descricao, Set<Permissao> novas) {
        this.nome = nome;
        this.descricao = descricao;
        // Altera a coleção no lugar, para o Hibernate gravar só a diferença
        permissoes.retainAll(novas);
        permissoes.addAll(novas);
    }

    public Set<Permissao> getPermissoes() {
        return admin ? Permissao.TODAS : Collections.unmodifiableSet(permissoes);
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getDescricao() { return descricao; }
    public boolean isAdmin() { return admin; }
}
