package br.com.avia.avia_api.dto.notificacao;

import jakarta.validation.constraints.NotNull;

public record EntregaNotificacaoDTO(
        @NotNull(message = "Informe se deseja receber notificações por e-mail")
        Boolean email,

        @NotNull(message = "Informe se deseja receber notificações pelo navegador")
        Boolean navegador
) {
}
