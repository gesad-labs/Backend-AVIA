package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.notificacao.NotificacaoResponseDTO;
import br.com.avia.avia_api.entity.*;
import br.com.avia.avia_api.enums.StatusTarefa;
import br.com.avia.avia_api.enums.TipoNotificacao;
import br.com.avia.avia_api.exception.RecursoNaoEncontradoException;
import br.com.avia.avia_api.exception.projeto.ProjetoNaoEncontradoException;
import br.com.avia.avia_api.repository.NotificacaoProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.NotificacaoRepository;
import br.com.avia.avia_api.repository.PreferenciaNotificacaoRepository;
import br.com.avia.avia_api.repository.ProjetoRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.function.Predicate;

@Service
public class NotificacaoService {

    private static final int TAMANHO_COMECO_COMENTARIO = 80;

    private final NotificacaoRepository notificacaoRepository;
    private final NotificacaoProjetoUsuarioRepository notificacaoProjetoUsuarioRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ProjetoRepository projetoRepository;
    private final PreferenciaNotificacaoRepository preferenciaRepository;

    public NotificacaoService(
            NotificacaoRepository notificacaoRepository,
            NotificacaoProjetoUsuarioRepository notificacaoProjetoUsuarioRepository,
            SimpMessagingTemplate messagingTemplate,
            ProjetoRepository projetoRepository,
            PreferenciaNotificacaoRepository preferenciaRepository
    ) {
        this.notificacaoRepository = notificacaoRepository;
        this.notificacaoProjetoUsuarioRepository = notificacaoProjetoUsuarioRepository;
        this.messagingTemplate = messagingTemplate;
        this.projetoRepository = projetoRepository;
        this.preferenciaRepository = preferenciaRepository;
    }

    public void notificarUsuarioAdicionadoAoProjeto(Usuario usuario, Long projetoId) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(TipoNotificacao.ADICIONADO_PROJETO);

        notificar(usuario, projetoId, notificacao);
    }

    public void notificarUsuarioMencionadoEmComentario(Usuario usuario, Long projetoId, Comentario comentario) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(TipoNotificacao.MENCIONADO_COMENTARIO);
        notificacao.setComentario(comentario);

        notificar(usuario, projetoId, notificacao);
    }

    public void notificarAtribuicao(Usuario usuario, Long projetoId, Tarefa tarefa) {
        notificar(usuario, projetoId, sobreTarefa(TipoNotificacao.RESPONSAVEL_TAREFA, tarefa));
    }

    public void notificarNovoComentario(Usuario usuario, Long projetoId, Tarefa tarefa, Comentario comentario) {
        Notificacao notificacao = sobreTarefa(TipoNotificacao.NOVO_COMENTARIO, tarefa);
        notificacao.setComentario(comentario);

        notificar(usuario, projetoId, notificacao);
    }

    public void notificarMudancaStatus(Usuario usuario, Long projetoId, Tarefa tarefa, StatusTarefa anterior, StatusTarefa atual) {
        Notificacao notificacao = sobreTarefa(TipoNotificacao.MUDANCA_STATUS, tarefa);
        notificacao.setStatusAnterior(anterior);
        notificacao.setStatusAtual(atual);

        notificar(usuario, projetoId, notificacao);
    }

    public void notificarImpedimento(Usuario usuario, Long projetoId, Tarefa tarefa) {
        Notificacao notificacao = sobreTarefa(TipoNotificacao.IMPEDIMENTO, tarefa);
        notificacao.setStatusAnterior(tarefa.getStatus());

        notificar(usuario, projetoId, notificacao);
    }

    public void notificarBloqueio(Usuario usuario, Long projetoId, Tarefa tarefa) {
        Notificacao notificacao = sobreTarefa(TipoNotificacao.BLOQUEIO, tarefa);
        notificacao.setStatusAnterior(tarefa.getStatus());

        notificar(usuario, projetoId, notificacao);
    }

    private Notificacao sobreTarefa(TipoNotificacao tipo, Tarefa tarefa) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(tipo);
        notificacao.setTarefa(tarefa);
        return notificacao;
    }

    private void notificar(Usuario usuario, Long projetoId, Notificacao notificacao) {
        if (!eventoLigado(usuario.getId(), projetoId, notificacao.getTipo())) {
            return;
        }

        notificacaoRepository.save(notificacao);
        NotificacaoProjetoUsuario salva = notificacaoProjetoUsuarioRepository.save(
                new NotificacaoProjetoUsuario(projetoId, usuario, notificacao));

        if (navegadorLigado(usuario.getId())) {
            enviarNotificacaoEmTempoReal(usuario, projetoId, toResponseDTO(salva));
        }
    }

    private boolean eventoLigado(Long usuarioId, Long projetoId, TipoNotificacao tipo) {
        Predicate<PreferenciaNotificacao> evento = switch (tipo) {
            case ADICIONADO_PROJETO -> preferencia -> true;
            case RESPONSAVEL_TAREFA -> PreferenciaNotificacao::isAtribuicoes;
            case MENCIONADO_COMENTARIO -> PreferenciaNotificacao::isMencoes;
            case NOVO_COMENTARIO -> PreferenciaNotificacao::isNovosComentarios;
            case MUDANCA_STATUS -> PreferenciaNotificacao::isMudancaStatus;
            case IMPEDIMENTO, BLOQUEIO -> PreferenciaNotificacao::isImpedimentos;
        };

        return preferenciaRepository.findByUsuarioIdAndProjetoId(usuarioId, projetoId)
                .or(() -> preferenciaRepository.findByUsuarioIdAndProjetoIsNull(usuarioId))
                .map(evento::test)
                .orElse(true);
    }

    private boolean navegadorLigado(Long usuarioId) {
        return preferenciaRepository.findByUsuarioIdAndProjetoIsNull(usuarioId)
                .map(PreferenciaNotificacao::getEntregaNavegador)
                .orElse(true);
    }

    private void enviarNotificacaoEmTempoReal(Usuario usuario, Long projetoId, NotificacaoResponseDTO notificacao) {
        String emailUsuario = usuario.getEmail();
        String destino = "/queue/projetos/" + projetoId + "/notificacoes";

        Runnable envio = () -> messagingTemplate.convertAndSendToUser(emailUsuario, destino, notificacao);

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envio.run();
                }
            });
            return;
        }

        envio.run();
    }

    @Transactional(readOnly = true)
    public List<NotificacaoResponseDTO> listarNotificacoesDoProjeto(Long projetoId, String emailUsuario) {
        return notificacaoProjetoUsuarioRepository
                .findByProjetoIdAndUsuarioEmailOrderByNotificacaoCriadoEmDesc(
                        projetoId,
                        emailUsuario
                )
                .stream()
                .map(this::toResponseDTO)
                .toList();
    }

    @Transactional(readOnly = true)
    public Long contarNaoLidasDoProjeto(Long projetoId, String emailUsuario) {
        return notificacaoProjetoUsuarioRepository
                .countByProjetoIdAndUsuarioEmailAndLidaFalse(
                        projetoId,
                        emailUsuario
                );
    }

    @Transactional
    public void marcarComoLidaNoProjeto(Long projetoId, Long notificacaoProjetoUsuarioId, String emailUsuario) {
        NotificacaoProjetoUsuario notificacaoProjetoUsuario =
                notificacaoProjetoUsuarioRepository
                        .findByIdAndProjetoIdAndUsuarioEmail(
                                notificacaoProjetoUsuarioId,
                                projetoId,
                                emailUsuario
                        )
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Notificação não encontrada."));

        notificacaoProjetoUsuario.marcarLida();

        notificacaoProjetoUsuarioRepository.save(notificacaoProjetoUsuario);
    }

    private NotificacaoResponseDTO toResponseDTO(NotificacaoProjetoUsuario notificacaoProjetoUsuario) {
        Notificacao notificacao = notificacaoProjetoUsuario.getNotificacao();
        Projeto projeto = acharProjeto(notificacaoProjetoUsuario.getProjetoId());

        return new NotificacaoResponseDTO(
                notificacaoProjetoUsuario.getId(),
                notificacao.getTipo(),
                gerarMensagem(notificacao, projeto),
                notificacao.getTipo().getTitulo(),
                gerarDescricao(notificacao, projeto),
                projeto.getNome(),
                notificacaoProjetoUsuario.getLida(),
                notificacao.getCriadoEm()
        );
    }

    private String gerarMensagem(Notificacao notificacao, Projeto projeto) {
        return switch (notificacao.getTipo()) {
            case ADICIONADO_PROJETO -> "Você foi adicionado ao projeto " + projeto.getNome() + ".";
            case RESPONSAVEL_TAREFA -> "Você foi adicionado como responsável por uma tarefa.";
            case MENCIONADO_COMENTARIO -> "Você foi mencionado em um comentário.";
            case NOVO_COMENTARIO -> "Novo comentário em um card seu.";
            case MUDANCA_STATUS -> "Um card seu mudou de status.";
            case IMPEDIMENTO -> "Um card seu foi marcado como impedido.";
            case BLOQUEIO -> "Um card seu foi bloqueado por outro card.";
        };
    }

    private String gerarDescricao(Notificacao notificacao, Projeto projeto) {
        return switch (notificacao.getTipo()) {
            case ADICIONADO_PROJETO -> "Você foi adicionado ao projeto " + projeto.getNome() + ".";
            case RESPONSAVEL_TAREFA -> "Você foi atribuído a " + tituloDaTarefa(notificacao.getTarefa());
            case MENCIONADO_COMENTARIO, NOVO_COMENTARIO -> comecoDoComentario(notificacao.getComentario());
            case MUDANCA_STATUS -> rotulo(notificacao.getStatusAnterior()) + " -> " + rotulo(notificacao.getStatusAtual());
            case IMPEDIMENTO -> rotulo(notificacao.getStatusAnterior()) + " -> Impedido";
            case BLOQUEIO -> rotulo(notificacao.getStatusAnterior()) + " -> Bloqueado";
        };
    }

    private String comecoDoComentario(Comentario comentario) {
        if (comentario == null || comentario.getDescricao() == null) {
            return "Comentário removido.";
        }
        String texto = comentario.getDescricao().strip().replaceAll("\\s+", " ");
        return texto.length() <= TAMANHO_COMECO_COMENTARIO
                ? texto
                : texto.substring(0, TAMANHO_COMECO_COMENTARIO).stripTrailing() + "...";
    }

    private String tituloDaTarefa(Tarefa tarefa) {
        return tarefa != null ? tarefa.getTitulo() : "uma tarefa";
    }

    private String rotulo(StatusTarefa status) {
        if (status == null) {
            return "?";
        }
        return switch (status) {
            case A_FAZER -> "A Fazer";
            case FAZENDO -> "Fazendo";
            case TESTE -> "Em Teste";
            case CONCLUIDA -> "Concluída";
        };
    }

    private Projeto acharProjeto(Long projetoId){
        return projetoRepository.findById(projetoId).orElseThrow(ProjetoNaoEncontradoException::new);
    }

}
