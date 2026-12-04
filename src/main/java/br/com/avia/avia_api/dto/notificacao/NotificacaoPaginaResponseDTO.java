package br.com.avia.avia_api.dto.notificacao;

import java.util.List;

public record NotificacaoPaginaResponseDTO(
        List<NotificacaoResponseDTO> itens,
        int pagina,
        boolean temMais
) {
}
