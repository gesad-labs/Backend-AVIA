package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.comentario.ComentarioResponseDTO;
import br.com.avia.avia_api.dto.comentario.CriarComentarioRequestDTO;
import br.com.avia.avia_api.entity.Comentario;
import br.com.avia.avia_api.entity.ProjetoUsuario;
import br.com.avia.avia_api.entity.Tarefa;
import br.com.avia.avia_api.entity.Usuario;
import br.com.avia.avia_api.exception.RecursoNaoEncontradoException;
import br.com.avia.avia_api.exception.permissao.PermissaoNegadaException;
import br.com.avia.avia_api.exception.tarefa.TarefaNaoEncontradaException;
import br.com.avia.avia_api.exception.tarefa.TarefaNaoPertenceAoProjetoException;
import br.com.avia.avia_api.repository.ComentarioRepository;
import br.com.avia.avia_api.repository.ProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.TarefaRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ComentarioService {

    private final ComentarioRepository comentarioRepository;
    private final TarefaRepository tarefaRepository;
    private final ProjetoUsuarioRepository projetoUsuarioRepository;
    private final NotificacaoService notificacaoService;

    public ComentarioService(ComentarioRepository comentarioRepository,
                             TarefaRepository tarefaRepository,
                             ProjetoUsuarioRepository projetoUsuarioRepository,
                             NotificacaoService notificacaoService) {
        this.comentarioRepository = comentarioRepository;
        this.tarefaRepository = tarefaRepository;
        this.projetoUsuarioRepository = projetoUsuarioRepository;
        this.notificacaoService = notificacaoService;
    }

    @Transactional
    public ComentarioResponseDTO criarComentario(Long projetoId, Long tarefaId, CriarComentarioRequestDTO dto, String emailUsuario) {
        Tarefa tarefa = tarefaRepository.findById(tarefaId)
                .orElseThrow(TarefaNaoEncontradaException::new);

        if (!Objects.equals(tarefa.getProjetoId(), projetoId)) {
            throw new TarefaNaoPertenceAoProjetoException();
        }

        ProjetoUsuario autor = projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(projetoId, emailUsuario)
                .orElseThrow(PermissaoNegadaException::new);

        Comentario comentario = new Comentario(tarefaId, dto.descricao(), autor.getId());
        Comentario salvo = comentarioRepository.save(comentario);
        Set<String> emailsMencionados = obterEmailsMencionados(dto);
        notificarUsuariosMencionados(salvo, projetoId, emailsMencionados, autor.getUsuario(), tarefa);
        notificarEnvolvidosNoCard(tarefa, salvo, projetoId, autor.getUsuario(), emailsMencionados);

        return converterParaDTO(salvo, autor);
    }

    public List<ComentarioResponseDTO> listarComentarios(Long tarefaId) {
        tarefaRepository.findById(tarefaId)
                .orElseThrow(TarefaNaoEncontradaException::new);
        return converterParaDTO(comentarioRepository.findByTarefaIdOrderByIdAsc(tarefaId));
    }

    @Transactional
    public ComentarioResponseDTO alterarFlag(Long comentarioId) {
        Comentario comentario = comentarioRepository.findById(comentarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comentário não encontrado."));
        comentario.setImpedimento(!comentario.isImpedimento());
        return converterParaDTO(comentarioRepository.save(comentario));
    }

    @Transactional
    public void deletarComentario(Long tarefaId, Long comentarioId) {
        Comentario comentario = comentarioRepository.findById(comentarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comentário não encontrado."));
        if (!comentario.getTarefaId().equals(tarefaId)) {
            throw new RecursoNaoEncontradoException("Comentário não encontrado.");
        }
        comentarioRepository.delete(comentario);
    }

    @Transactional
    public ComentarioResponseDTO editarComentario(Long tarefaId, Long comentarioId, String novaDescricao) {
        Comentario comentario = comentarioRepository.findById(comentarioId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Comentário não encontrado."));
        if (!comentario.getTarefaId().equals(tarefaId)) {
            throw new RecursoNaoEncontradoException("Comentário não encontrado.");
        }
        comentario.setDescricao(novaDescricao);
        return converterParaDTO(comentarioRepository.save(comentario));
    }

    private ComentarioResponseDTO converterParaDTO(Comentario comentario) {
        return converterParaDTO(List.of(comentario)).get(0);
    }

    // Busca os autores de uma vez para não fazer uma consulta por comentário
    private List<ComentarioResponseDTO> converterParaDTO(List<Comentario> comentarios) {
        Set<Long> autoresIds = comentarios.stream()
                .map(Comentario::getProjetoUsuarioId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, ProjetoUsuario> autores = autoresIds.isEmpty() ? Map.of()
                : projetoUsuarioRepository.findComUsuarioByIdIn(autoresIds).stream()
                        .collect(Collectors.toMap(ProjetoUsuario::getId, pu -> pu));

        return comentarios.stream()
                .map(c -> converterParaDTO(c, autores.get(c.getProjetoUsuarioId())))
                .collect(Collectors.toList());
    }

    // Caso o autor saia do peojeto, nome e e-mail vão nulos e o front mostra "Usuário"
    private ComentarioResponseDTO converterParaDTO(Comentario comentario, ProjetoUsuario autor) {
        Usuario usuario = autor != null ? autor.getUsuario() : null;
        return new ComentarioResponseDTO(
                comentario.getId(),
                comentario.getTarefaId(),
                comentario.getDescricao(),
                comentario.getProjetoUsuarioId(),
                usuario != null ? usuario.getNome() : null,
                usuario != null ? usuario.getEmail() : null,
                comentario.isImpedimento(),
                comentario.getCriadoEm()
        );
    }

    private Set<String> obterEmailsMencionados(CriarComentarioRequestDTO dto) {
        Set<String> emails = new LinkedHashSet<>();

        if (dto.emailsMencionados() != null) {
            dto.emailsMencionados().forEach(email -> adicionarEmailNormalizado(emails, email));
        }

        return emails;
    }

    private void notificarUsuariosMencionados(Comentario comentario, Long projetoId, Set<String> emailsMencionados,
                                              Usuario autor, Tarefa tarefa) {
        emailsMencionados.forEach(email ->
                projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(projetoId, email)
                        .map(ProjetoUsuario::getUsuario)
                        .ifPresent(usuario ->
                                notificacaoService.notificarUsuarioMencionadoEmComentario(usuario, projetoId, comentario, autor, tarefa))
        );
    }

    private void notificarEnvolvidosNoCard(Tarefa tarefa, Comentario comentario, Long projetoId, Usuario autor,
                                           Set<String> emailsMencionados) {
        Map<Long, Usuario> envolvidos = new LinkedHashMap<>();
        Usuario criador = tarefa.getCriadoPor();
        if (criador != null && projetoUsuarioRepository.existsByProjetoIdAndUsuarioId(projetoId, criador.getId())) {
            envolvidos.put(criador.getId(), criador);
        }
        projetoUsuarioRepository.findResponsaveisDaTarefa(tarefa.getId())
                .forEach(usuario -> envolvidos.putIfAbsent(usuario.getId(), usuario));

        envolvidos.values().stream()
                .filter(usuario -> !usuario.getId().equals(autor.getId()))
                .filter(usuario -> !emailsMencionados.contains(usuario.getEmail().toLowerCase(Locale.ROOT)))
                .forEach(usuario -> notificacaoService.notificarNovoComentario(usuario, projetoId, tarefa, comentario));
    }

    private void adicionarEmailNormalizado(Set<String> emails, String email) {
        if (email != null && !email.isBlank()) {
            emails.add(email.trim().toLowerCase(Locale.ROOT));
        }
    }
}
