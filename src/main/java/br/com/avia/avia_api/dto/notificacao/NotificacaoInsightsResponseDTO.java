package br.com.avia.avia_api.dto.notificacao;

import java.util.List;

public record NotificacaoInsightsResponseDTO(
        long total,
        long mencoes,
        long alertasSistema,
        long problemasIdentificados,
        List<PessoaRelacionadaDTO> pessoasRelacionadas,
        List<NotificacaoResponseDTO> mencoesRecentes
) {
}
