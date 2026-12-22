package br.com.estoque.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.time.OffsetDateTime;

@Entity
@Table(name = "fornecedor")
@BatchSize(size = 100)
public class Fornecedor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(length = 14, unique = true)
    private String cnpj;

    @Column(length = 150)
    private String email;

    @Column(length = 20)
    private String telefone;

    /** Pessoa com quem falar no fornecedor. */
    @Column(name = "nome_contato", length = 100)
    private String nomeContato;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    protected Fornecedor() {
    }

    public Fornecedor(String nome, String cnpj, String email, String telefone, String nomeContato) {
        atualizar(nome, cnpj, email, telefone, nomeContato);
    }

    @PrePersist
    void prePersist() {
        criadoEm = OffsetDateTime.now();
    }

    public void atualizar(String nome, String cnpj, String email, String telefone, String nomeContato) {
        this.nome = nome;
        this.cnpj = cnpj;
        this.email = email;
        this.telefone = telefone;
        this.nomeContato = nomeContato;
    }

    public void inativar() { this.ativo = false; }
    public void ativar() { this.ativo = true; }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getCnpj() { return cnpj; }
    public String getEmail() { return email; }
    public String getTelefone() { return telefone; }
    public String getNomeContato() { return nomeContato; }
    public boolean isAtivo() { return ativo; }
    public OffsetDateTime getCriadoEm() { return criadoEm; }
}
