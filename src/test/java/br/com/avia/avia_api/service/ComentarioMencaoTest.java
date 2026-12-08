package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.comentario.CriarComentarioRequestDTO;
import br.com.avia.avia_api.entity.Comentario;
import br.com.avia.avia_api.entity.ProjetoUsuario;
import br.com.avia.avia_api.entity.Tarefa;
import br.com.avia.avia_api.entity.Usuario;
import br.com.avia.avia_api.repository.ComentarioRepository;
import br.com.avia.avia_api.repository.ProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.TarefaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ComentarioMencaoTest {

    private static final Long PROJETO_ID = 1L;
    private static final Long TAREFA_ID = 2L;
    private static final String EMAIL_AUTOR = "autor@avia.com";

    @Mock private ComentarioRepository comentarioRepository;
    @Mock private TarefaRepository tarefaRepository;
    @Mock private ProjetoUsuarioRepository projetoUsuarioRepository;
    @Mock private NotificacaoService notificacaoService;

    @InjectMocks
    private ComentarioService comentarioService;

    private Usuario autor;

    @BeforeEach
    void setUp() {
        autor = usuario(1L, "Autor", EMAIL_AUTOR);

        Tarefa tarefa = new Tarefa();
        ReflectionTestUtils.setField(tarefa, "id", TAREFA_ID);
        tarefa.setProjetoId(PROJETO_ID);
        when(tarefaRepository.findById(TAREFA_ID)).thenReturn(Optional.of(tarefa));

        ProjetoUsuario vinculoAutor = new ProjetoUsuario();
        vinculoAutor.setUsuario(autor);
        ReflectionTestUtils.setField(vinculoAutor, "id", 100L);
        when(projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(PROJETO_ID, EMAIL_AUTOR))
                .thenReturn(Optional.of(vinculoAutor));

        when(comentarioRepository.save(any(Comentario.class))).thenAnswer(i -> i.getArgument(0));
        when(projetoUsuarioRepository.findResponsaveisDaTarefa(any())).thenReturn(List.of());
    }

    @Test
    void mencaoAMembroDoProjetoGeraNotificacao() {
        Usuario membro = usuario(2L, "Membro", "membro@avia.com");
        ProjetoUsuario vinculo = new ProjetoUsuario();
        vinculo.setUsuario(membro);
        when(projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(PROJETO_ID, "membro@avia.com"))
                .thenReturn(Optional.of(vinculo));

        comentarioService.criarComentario(PROJETO_ID, TAREFA_ID,
                new CriarComentarioRequestDTO("oi", List.of("membro@avia.com")), EMAIL_AUTOR);

        verify(notificacaoService).notificarUsuarioMencionadoEmComentario(
                eq(membro), eq(PROJETO_ID), any(), eq(autor), any());
    }

    @Test
    void mencaoAQuemNaoEMembroDoProjetoNaoGeraNotificacao() {
        when(projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(PROJETO_ID, "fora@avia.com"))
                .thenReturn(Optional.empty());

        comentarioService.criarComentario(PROJETO_ID, TAREFA_ID,
                new CriarComentarioRequestDTO("oi", List.of("fora@avia.com")), EMAIL_AUTOR);

        verify(notificacaoService, never()).notificarUsuarioMencionadoEmComentario(any(), any(), any(), any(), any());
    }

    private Usuario usuario(Long id, String nome, String email) {
        Usuario usuario = new Usuario(nome, email, "senha");
        ReflectionTestUtils.setField(usuario, "id", id);
        return usuario;
    }
}
