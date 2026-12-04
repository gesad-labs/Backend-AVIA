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
    BLOQUEIO("Bloqueio"),
    ALERTA_SISTEMA("Alerta do Sistema"),
    PROBLEMA_IDENTIFICADO("Problema Identificado");

    private final String titulo;

    TipoNotificacao(String titulo) {
        this.titulo = titulo;
    }
}
