package br.com.avia.avia_api.dto.notificacao;

import jakarta.validation.constraints.NotNull;

public record EventosNotificacaoDTO(
        @NotNull(message = "Informe se deseja receber notificações de novos comentários")
        Boolean novosComentarios,

        @NotNull(message = "Informe se deseja receber notificações de mudança de status")
        Boolean mudancaStatus,

        @NotNull(message = "Informe se deseja receber notificações de menções")
        Boolean mencoes,

        @NotNull(message = "Informe se deseja receber notificações de atribuição de tarefas")
        Boolean atribuicoes,

        @NotNull(message = "Informe se deseja receber notificações de impedimentos e bloqueios")
        Boolean impedimentos
) {
}
