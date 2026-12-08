package br.com.avia.avia_api.controller;

import br.com.avia.avia_api.dto.notificacao.NotificacaoContadorResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoInsightsResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoPaginaResponseDTO;
import br.com.avia.avia_api.enums.FiltroNotificacao;
import br.com.avia.avia_api.service.NotificacaoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// historico GLOBAL do usuario (todas as notificacoes de todos os projetos), usado pelo botao de notificacoes
@RestController
@RequestMapping("/notificacoes")
@Tag(name = "Notificacao", description = "Gerenciamento de notificação")
public class NotificacaoHistoricoController {

    // teto da pagina (6 por pagina): evita OFFSET gigante; acima disso responde 400
    static final int PAGINA_MAXIMA = 1000;

    private final NotificacaoService notificacaoService;

    public NotificacaoHistoricoController(NotificacaoService notificacaoService) {
        this.notificacaoService = notificacaoService;
    }

    @GetMapping
    public NotificacaoPaginaResponseDTO listar(
            @RequestParam(defaultValue = "TODAS") FiltroNotificacao filtro,
            @RequestParam(defaultValue = "0") @Min(0) @Max(PAGINA_MAXIMA) int pagina,
            Authentication authentication
    ) {
        return notificacaoService.listarHistorico(authentication.getName(), filtro, pagina);
    }

    @GetMapping("/contador")
    public NotificacaoContadorResponseDTO contador(Authentication authentication) {
        return new NotificacaoContadorResponseDTO(notificacaoService.contarNaoLidas(authentication.getName()));
    }

    @GetMapping("/insights")
    public NotificacaoInsightsResponseDTO insights(Authentication authentication) {
        return notificacaoService.obterInsights(authentication.getName());
    }

    // em lote: marca como lidas as nao lidas do proprio usuario (e-mail do JWT).
    // filtro opcional: MENCOES marca so as mencoes; TODAS e NAO_LIDAS (padrao) marcam todas.
    // Rota literal "/lidas" nao conflita com "/{notificacaoId}/lida".
    @PatchMapping("/lidas")
    public ResponseEntity<Void> marcarTodasComoLidas(
            @RequestParam(defaultValue = "TODAS") FiltroNotificacao filtro,
            Authentication authentication
    ) {
        notificacaoService.marcarTodasComoLidas(authentication.getName(), filtro);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{notificacaoId}/lida")
    public ResponseEntity<Void> marcarComoLida(@PathVariable Long notificacaoId, Authentication authentication) {
        notificacaoService.marcarComoLida(notificacaoId, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
