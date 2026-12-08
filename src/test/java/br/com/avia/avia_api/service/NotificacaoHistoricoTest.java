package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.notificacao.NotificacaoInsightsResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoPaginaResponseDTO;
import br.com.avia.avia_api.entity.Notificacao;
import br.com.avia.avia_api.entity.NotificacaoProjetoUsuario;
import br.com.avia.avia_api.entity.Projeto;
import br.com.avia.avia_api.entity.Usuario;
import br.com.avia.avia_api.enums.FiltroNotificacao;
import br.com.avia.avia_api.enums.TipoNotificacao;
import br.com.avia.avia_api.exception.RecursoNaoEncontradoException;
import br.com.avia.avia_api.repository.NotificacaoProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.NotificacaoProjetoUsuarioRepository.ContagemPorTipo;
import br.com.avia.avia_api.repository.NotificacaoRepository;
import br.com.avia.avia_api.repository.ProjetoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.SliceImpl;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificacaoHistoricoTest {

    private static final String EMAIL = "membro@avia.com";
    private static final Long PROJETO_ID = 1L;

    @Mock private NotificacaoRepository notificacaoRepository;
    @Mock private NotificacaoProjetoUsuarioRepository vinculoRepository;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private ProjetoRepository projetoRepository;

    @InjectMocks
    private NotificacaoService service;

    private Usuario destinatario;
    private Usuario ana;
    private Usuario bruno;

    @BeforeEach
    void setUp() {
        destinatario = usuario(10L, "Membro", EMAIL);
        ana = usuario(20L, "Ana", "ana@avia.com");
        bruno = usuario(21L, "Bruno", "bruno@avia.com");

        Projeto projeto = new Projeto();
        projeto.setNome("Projeto Avia");
        ReflectionTestUtils.setField(projeto, "id", PROJETO_ID);
        when(projetoRepository.findAllById(any())).thenReturn(List.of(projeto));
    }

    // ---- criterios 4 e 7: filtros e tamanho da pagina

    @Test
    void filtroTodasNaoRestringeNemLidasNemTipo() {
        stubHistorico(List.of(), false);

        service.listarHistorico(EMAIL, FiltroNotificacao.TODAS, 0);

        verify(vinculoRepository).buscarHistorico(
                eq(EMAIL), eq(false), eq(false), eq(TipoNotificacao.MENCIONADO_COMENTARIO),
                any(Pageable.class));
    }

    @Test
    void filtroNaoLidasLigaSomenteNaoLidas() {
        stubHistorico(List.of(), false);

        service.listarHistorico(EMAIL, FiltroNotificacao.NAO_LIDAS, 0);

        verify(vinculoRepository).buscarHistorico(
                eq(EMAIL), eq(true), eq(false), any(), any());
    }

    @Test
    void filtroMencoesLigaSomenteMencoes() {
        stubHistorico(List.of(), false);

        service.listarHistorico(EMAIL, FiltroNotificacao.MENCOES, 0);

        verify(vinculoRepository).buscarHistorico(
                eq(EMAIL), eq(false), eq(true), any(), any());
    }

    @Test
    void paginaTemTamanhoSeisEPaginaNegativaViraZero() {
        stubHistorico(List.of(), false);

        NotificacaoPaginaResponseDTO resposta = service.listarHistorico(EMAIL, FiltroNotificacao.TODAS, -3);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(vinculoRepository).buscarHistorico(
                any(), anyBoolean(), anyBoolean(), any(), captor.capture());

        assertThat(captor.getValue().getPageSize()).isEqualTo(6);
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(resposta.pagina()).isZero();
    }

    // ---- criterio 8: carregar mais

    @Test
    void numeroDaPaginaEhRepassadoParaAQuery() {
        stubHistorico(List.of(), false);

        NotificacaoPaginaResponseDTO resposta = service.listarHistorico(EMAIL, FiltroNotificacao.TODAS, 2);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(vinculoRepository).buscarHistorico(
                any(), anyBoolean(), anyBoolean(), any(), captor.capture());

        assertThat(captor.getValue().getPageNumber()).isEqualTo(2);
        assertThat(resposta.pagina()).isEqualTo(2);
    }

    @Test
    void temMaisRefleteOHasNextDoSlice() {
        stubHistorico(List.of(vinculo(1L, TipoNotificacao.ADICIONADO_PROJETO, null)), true);

        NotificacaoPaginaResponseDTO resposta = service.listarHistorico(EMAIL, FiltroNotificacao.TODAS, 0);

        assertThat(resposta.itens()).hasSize(1);
        assertThat(resposta.temMais()).isTrue();
    }

    // ---- DTO e mensagens

    @Test
    void mencaoMostraAutorEIdentificaOProjeto() {
        stubHistorico(List.of(vinculo(1L, TipoNotificacao.MENCIONADO_COMENTARIO, ana)), false);

        var item = service.listarHistorico(EMAIL, FiltroNotificacao.MENCOES, 0).itens().get(0);

        assertThat(item.autorNome()).isEqualTo("Ana");
        assertThat(item.autorId()).isEqualTo(20L);
        assertThat(item.nomeProjeto()).isEqualTo("Projeto Avia");
        assertThat(item.projetoId()).isEqualTo(PROJETO_ID);
        assertThat(item.mensagem()).contains("Ana").contains("mencionou");
        assertThat(item.lida()).isFalse();
    }

    @Test
    void alertaUsaAMensagemGravadaEPossuiFallback() {
        NotificacaoProjetoUsuario comTexto = vinculo(1L, TipoNotificacao.ALERTA_SISTEMA, null);
        comTexto.getNotificacao().setMensagem("Manutencao as 22h");
        NotificacaoProjetoUsuario semTexto = vinculo(2L, TipoNotificacao.PROBLEMA_IDENTIFICADO, null);
        stubHistorico(List.of(comTexto, semTexto), false);

        var itens = service.listarHistorico(EMAIL, FiltroNotificacao.TODAS, 0).itens();

        assertThat(itens.get(0).mensagem()).isEqualTo("Manutencao as 22h");
        assertThat(itens.get(1).mensagem()).isEqualTo("Problema identificado.");
    }

    // ---- criterio 1: contador

    @Test
    void contadorRetornaQuantidadeDeNaoLidas() {
        when(vinculoRepository.countByUsuarioEmailAndLidaFalse(EMAIL)).thenReturn(4L);

        assertThat(service.contarNaoLidas(EMAIL)).isEqualTo(4L);
    }

    // ---- criterio 5: insights

    @Test
    void insightsSomamPorTipo() {
        when(vinculoRepository.contarPorTipo(EMAIL)).thenReturn(List.of(
                contagem(TipoNotificacao.MENCIONADO_COMENTARIO, 3),
                contagem(TipoNotificacao.ALERTA_SISTEMA, 2),
                contagem(TipoNotificacao.PROBLEMA_IDENTIFICADO, 1),
                contagem(TipoNotificacao.ADICIONADO_PROJETO, 4)));
        when(vinculoRepository.findTop5ByUsuarioEmailAndNotificacaoTipoOrderByNotificacaoCriadoEmDescIdDesc(
                eq(EMAIL), any())).thenReturn(List.of());

        NotificacaoInsightsResponseDTO insights = service.obterInsights(EMAIL);

        assertThat(insights.total()).isEqualTo(10);
        assertThat(insights.mencoes()).isEqualTo(3);
        assertThat(insights.alertasSistema()).isEqualTo(2);
        assertThat(insights.problemasIdentificados()).isEqualTo(1);
    }

    @Test
    void insightsListamPessoasDeTodasAsMencoesSemRepetir() {
        when(vinculoRepository.contarPorTipo(EMAIL)).thenReturn(List.of());
        when(vinculoRepository.findTop5ByUsuarioEmailAndNotificacaoTipoOrderByNotificacaoCriadoEmDescIdDesc(
                eq(EMAIL), eq(TipoNotificacao.MENCIONADO_COMENTARIO))).thenReturn(List.of(
                vinculo(1L, TipoNotificacao.MENCIONADO_COMENTARIO, ana)));
        // a query de autores distintos cobre alem das 5 mencoes recentes (Bruno so mencionou ha muito tempo)
        when(vinculoRepository.buscarAutoresDeMencoes(EMAIL, TipoNotificacao.MENCIONADO_COMENTARIO))
                .thenReturn(List.of(pessoa(20L, "Ana"), pessoa(21L, "Bruno")));

        NotificacaoInsightsResponseDTO insights = service.obterInsights(EMAIL);

        assertThat(insights.mencoesRecentes()).hasSize(1);
        assertThat(insights.pessoasRelacionadas()).extracting("nome").containsExactly("Ana", "Bruno");
    }

    // ---- marcar todas como lidas (lote)

    @Test
    void marcarTodasComoLidasSemFiltroAfetaTodosOsTiposDoUsuario() {
        when(vinculoRepository.marcarNaoLidasComoLidas(any(), anyBoolean(), any())).thenReturn(3);

        int afetadas = service.marcarTodasComoLidas(EMAIL, FiltroNotificacao.TODAS);

        assertThat(afetadas).isEqualTo(3);
        verify(vinculoRepository).marcarNaoLidasComoLidas(EMAIL, true, TipoNotificacao.MENCIONADO_COMENTARIO);
    }

    @Test
    void marcarTodasComoLidasComFiltroNaoLidasAfetaTodosOsTipos() {
        service.marcarTodasComoLidas(EMAIL, FiltroNotificacao.NAO_LIDAS);

        verify(vinculoRepository).marcarNaoLidasComoLidas(EMAIL, true, TipoNotificacao.MENCIONADO_COMENTARIO);
    }

    @Test
    void marcarTodasComoLidasComFiltroMencoesRestringeAoTipoMencao() {
        service.marcarTodasComoLidas(EMAIL, FiltroNotificacao.MENCOES);

        verify(vinculoRepository).marcarNaoLidasComoLidas(EMAIL, false, TipoNotificacao.MENCIONADO_COMENTARIO);
    }

    // ---- mensagem de alerta: tamanho

    @Test
    void alertaComMensagemMaiorQueAColunaELancaExcecao() {
        String longa = "x".repeat(NotificacaoService.TAMANHO_MAXIMO_MENSAGEM + 1);

        assertThatThrownBy(() -> service.notificarAlertaOuProblema(
                destinatario, PROJETO_ID, TipoNotificacao.ALERTA_SISTEMA, longa))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- marcar como lida

    @Test
    void marcarComoLidaAtualizaOVinculoDoProprioUsuario() {
        NotificacaoProjetoUsuario vinculo = vinculo(7L, TipoNotificacao.ADICIONADO_PROJETO, null);
        when(vinculoRepository.findByIdAndUsuarioEmail(7L, EMAIL)).thenReturn(Optional.of(vinculo));

        service.marcarComoLida(7L, EMAIL);

        assertThat(vinculo.getLida()).isTrue();
    }

    @Test
    void marcarComoLidaDeOutroUsuarioLancaNaoEncontrado() {
        when(vinculoRepository.findByIdAndUsuarioEmail(7L, "outro@avia.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.marcarComoLida(7L, "outro@avia.com"))
                .isInstanceOf(RecursoNaoEncontradoException.class);
    }

    @Test
    void alertaComTipoInvalidoELancaExcecao() {
        assertThatThrownBy(() -> service.notificarAlertaOuProblema(
                destinatario, PROJETO_ID, TipoNotificacao.MENCIONADO_COMENTARIO, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- helpers

    private void stubHistorico(List<NotificacaoProjetoUsuario> itens, boolean temMais) {
        when(vinculoRepository.buscarHistorico(
                any(), anyBoolean(), anyBoolean(), any(), any(Pageable.class)))
                .thenReturn(new SliceImpl<>(itens, org.springframework.data.domain.PageRequest.of(0, 6), temMais));
    }

    private NotificacaoProjetoUsuario vinculo(Long id, TipoNotificacao tipo, Usuario autor) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(tipo);
        notificacao.setAutor(autor);

        NotificacaoProjetoUsuario vinculo = new NotificacaoProjetoUsuario(PROJETO_ID, destinatario, notificacao);
        ReflectionTestUtils.setField(vinculo, "id", id);
        return vinculo;
    }

    private Usuario usuario(Long id, String nome, String email) {
        Usuario usuario = new Usuario(nome, email, "senha");
        ReflectionTestUtils.setField(usuario, "id", id);
        return usuario;
    }

    private NotificacaoProjetoUsuarioRepository.PessoaRelacionada pessoa(Long id, String nome) {
        return new NotificacaoProjetoUsuarioRepository.PessoaRelacionada() {
            @Override public Long getId() { return id; }
            @Override public String getNome() { return nome; }
        };
    }

    private ContagemPorTipo contagem(TipoNotificacao tipo, long quantidade) {
        return new ContagemPorTipo() {
            @Override public TipoNotificacao getTipo() { return tipo; }
            @Override public Long getQuantidade() { return quantidade; }
        };
    }
}
