package br.com.avia.avia_api.dto.notificacao;

import br.com.avia.avia_api.enums.FrequenciaNotificacao;

import java.util.List;

public record PreferenciaNotificacaoResponseDTO(
        Long projetoId,
        boolean personalizado,
        EventosNotificacaoDTO eventos,
        EntregaNotificacaoDTO entrega,
        FrequenciaNotificacao frequencia,
        NaoPerturbeDTO naoPerturbe,
        List<String> diferencasDoGlobal
) {
}
