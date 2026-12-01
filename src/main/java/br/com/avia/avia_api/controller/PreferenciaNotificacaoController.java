package br.com.avia.avia_api.controller;

import br.com.avia.avia_api.dto.notificacao.PreferenciaNotificacaoRequestDTO;
import br.com.avia.avia_api.dto.notificacao.PreferenciaNotificacaoResponseDTO;
import br.com.avia.avia_api.service.PreferenciaNotificacaoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/usuario/eu/preferencias-notificacao")
@Tag(name = "Preferências de notificação", description = "Configuração das notificações do usuário logado")
public class PreferenciaNotificacaoController {

    private final PreferenciaNotificacaoService preferenciaService;

    public PreferenciaNotificacaoController(PreferenciaNotificacaoService preferenciaService) {
        this.preferenciaService = preferenciaService;
    }

    // Sem projetoId = Todos os Projetos ; Com projetoId = Projeto específico
    @GetMapping
    public PreferenciaNotificacaoResponseDTO buscar(
            Authentication authentication,
            @RequestParam(required = false) Long projetoId) {
        return preferenciaService.buscar(authentication.getName(), projetoId);
    }

    @PutMapping
    public PreferenciaNotificacaoResponseDTO salvar(
            Authentication authentication,
            @RequestParam(required = false) Long projetoId,
            @RequestBody @Valid PreferenciaNotificacaoRequestDTO dto) {
        return preferenciaService.salvar(authentication.getName(), projetoId, dto);
    }

    @DeleteMapping
    public PreferenciaNotificacaoResponseDTO restaurarPadroes(Authentication authentication) {
        return preferenciaService.restaurarPadroes(authentication.getName());
    }
}
