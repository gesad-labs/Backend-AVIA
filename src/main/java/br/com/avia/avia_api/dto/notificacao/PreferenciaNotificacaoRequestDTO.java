package br.com.avia.avia_api.dto.notificacao;

import br.com.avia.avia_api.enums.FrequenciaNotificacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record PreferenciaNotificacaoRequestDTO(
        @NotNull(message = "Os eventos de notificação são obrigatórios")
        @Valid
        EventosNotificacaoDTO eventos,

        @NotNull(message = "O método de entrega é obrigatório")
        @Valid
        EntregaNotificacaoDTO entrega,

        @NotNull(message = "A frequência é obrigatória")
        FrequenciaNotificacao frequencia,

        @NotNull(message = "O período de não perturbe é obrigatório")
        @Valid
        NaoPerturbeDTO naoPerturbe
) {
}
