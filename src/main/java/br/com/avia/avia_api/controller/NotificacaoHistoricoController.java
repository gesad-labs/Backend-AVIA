package br.com.avia.avia_api.controller;

import br.com.avia.avia_api.dto.notificacao.NotificacaoContadorResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoInsightsResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoPaginaResponseDTO;
import br.com.avia.avia_api.enums.FiltroNotificacao;
import br.com.avia.avia_api.service.NotificacaoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// historico GLOBAL do usuario (todas as notificacoes de todos os projetos), usado pelo botao de notificacoes
@RestController
@RequestMapping("/notificacoes")
@Tag(name = "Notificacao", description = "Gerenciamento de notificação")
public class NotificacaoHistoricoController {

    private final NotificacaoService notificacaoService;

    public NotificacaoHistoricoController(NotificacaoService notificacaoService) {
        this.notificacaoService = notificacaoService;
    }

    @GetMapping
    public NotificacaoPaginaResponseDTO listar(
            @RequestParam(defaultValue = "TODAS") FiltroNotificacao filtro,
            @RequestParam(defaultValue = "0") int pagina,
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

    @PatchMapping("/{notificacaoId}/lida")
    public ResponseEntity<Void> marcarComoLida(@PathVariable Long notificacaoId, Authentication authentication) {
        notificacaoService.marcarComoLida(notificacaoId, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
