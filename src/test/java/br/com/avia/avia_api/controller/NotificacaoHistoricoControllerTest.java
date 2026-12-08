package br.com.avia.avia_api.controller;

import br.com.avia.avia_api.dto.notificacao.NotificacaoPaginaResponseDTO;
import br.com.avia.avia_api.enums.FiltroNotificacao;
import br.com.avia.avia_api.exception.GlobalExceptionHandler;
import br.com.avia.avia_api.service.NotificacaoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.security.Principal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificacaoHistoricoControllerTest {

    private static final String EMAIL = "membro@avia.com";

    private NotificacaoService service;
    private MockMvc mvc;
    private final Principal usuario = new UsernamePasswordAuthenticationToken(EMAIL, "n/a", List.of());

    @BeforeEach
    void setUp() {
        service = mock(NotificacaoService.class);
        mvc = MockMvcBuilders.standaloneSetup(new NotificacaoHistoricoController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // ---- PATCH /notificacoes/lidas (lote)

    @Test
    void patchLidasSemFiltroResponde204ComEmailDoToken() throws Exception {
        mvc.perform(patch("/notificacoes/lidas").principal(usuario))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(service).marcarTodasComoLidas(EMAIL, FiltroNotificacao.TODAS);
    }

    @Test
    void patchLidasAceitaFiltroMencoes() throws Exception {
        mvc.perform(patch("/notificacoes/lidas").param("filtro", "MENCOES").principal(usuario))
                .andExpect(status().isNoContent());

        verify(service).marcarTodasComoLidas(EMAIL, FiltroNotificacao.MENCOES);
    }

    @Test
    void patchLidasIgnoraEmailEnviadoNoRequest() throws Exception {
        mvc.perform(patch("/notificacoes/lidas").param("email", "outro@avia.com").principal(usuario))
                .andExpect(status().isNoContent());

        verify(service).marcarTodasComoLidas(EMAIL, FiltroNotificacao.TODAS);
        verify(service, never()).marcarTodasComoLidas(eq("outro@avia.com"), any());
    }

    @Test
    void patchLidasComFiltroInvalidoResponde400() throws Exception {
        mvc.perform(patch("/notificacoes/lidas").param("filtro", "XYZ").principal(usuario))
                .andExpect(status().isBadRequest());

        verify(service, never()).marcarTodasComoLidas(anyString(), any());
    }

    @Test
    void patchPorIdContinuaFuncionando() throws Exception {
        mvc.perform(patch("/notificacoes/7/lida").principal(usuario))
                .andExpect(status().isNoContent());

        verify(service).marcarComoLida(7L, EMAIL);
    }

    // ---- teto da pagina

    @Test
    void paginaNegativaResponde400() throws Exception {
        mvc.perform(get("/notificacoes").param("pagina", "-1").principal(usuario))
                .andExpect(status().isBadRequest());

        verify(service, never()).listarHistorico(anyString(), any(), anyInt());
    }

    @Test
    void paginaAcimaDoTetoResponde400() throws Exception {
        mvc.perform(get("/notificacoes")
                        .param("pagina", String.valueOf(NotificacaoHistoricoController.PAGINA_MAXIMA + 1))
                        .principal(usuario))
                .andExpect(status().isBadRequest());

        verify(service, never()).listarHistorico(anyString(), any(), anyInt());
    }

    @Test
    void paginaNoTetoEPaginaZeroSaoAceitas() throws Exception {
        when(service.listarHistorico(anyString(), any(), anyInt()))
                .thenReturn(new NotificacaoPaginaResponseDTO(List.of(), 0, false));

        mvc.perform(get("/notificacoes").param("pagina", "0").principal(usuario))
                .andExpect(status().isOk());
        mvc.perform(get("/notificacoes")
                        .param("pagina", String.valueOf(NotificacaoHistoricoController.PAGINA_MAXIMA))
                        .principal(usuario))
                .andExpect(status().isOk());

        verify(service).listarHistorico(EMAIL, FiltroNotificacao.TODAS, 0);
        verify(service).listarHistorico(EMAIL, FiltroNotificacao.TODAS, NotificacaoHistoricoController.PAGINA_MAXIMA);
    }

    @Test
    void semParametroPaginaUsaZero() throws Exception {
        when(service.listarHistorico(anyString(), any(), anyInt()))
                .thenReturn(new NotificacaoPaginaResponseDTO(List.of(), 0, false));

        mvc.perform(get("/notificacoes").principal(usuario)).andExpect(status().isOk());

        verify(service).listarHistorico(EMAIL, FiltroNotificacao.TODAS, 0);
    }
}
