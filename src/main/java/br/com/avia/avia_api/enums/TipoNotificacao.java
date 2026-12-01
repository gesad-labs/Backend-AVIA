package br.com.avia.avia_api.enums;

import lombok.Getter;

@Getter
public enum TipoNotificacao {
    ADICIONADO_PROJETO("Adicionado ao Projeto"),
    RESPONSAVEL_TAREFA("Atribuição"),
    MENCIONADO_COMENTARIO("Menção"),
    NOVO_COMENTARIO("Novo Comentário"),
    MUDANCA_STATUS("Mudança de Status"),
    IMPEDIMENTO("Impedimento"),
    BLOQUEIO("Bloqueio");

    private final String titulo;

    TipoNotificacao(String titulo) {
        this.titulo = titulo;
    }
}
