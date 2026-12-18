package br.com.estoque.domain;

/** Por onde o aviso de estoque baixo chega. Por enquanto só e-mail está disponível. */
public enum CanalAviso {
    EMAIL,
    SMS,
    WHATSAPP
}
