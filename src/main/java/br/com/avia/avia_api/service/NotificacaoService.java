package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.notificacao.NotificacaoInsightsResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoPaginaResponseDTO;
import br.com.avia.avia_api.dto.notificacao.NotificacaoResponseDTO;
import br.com.avia.avia_api.dto.notificacao.PessoaRelacionadaDTO;
import br.com.avia.avia_api.entity.*;
import br.com.avia.avia_api.enums.FiltroNotificacao;
import br.com.avia.avia_api.enums.StatusTarefa;
import br.com.avia.avia_api.enums.TipoNotificacao;
import br.com.avia.avia_api.exception.RecursoNaoEncontradoException;
import br.com.avia.avia_api.exception.projeto.ProjetoNaoEncontradoException;
import br.com.avia.avia_api.repository.NotificacaoProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.NotificacaoRepository;
import br.com.avia.avia_api.repository.PreferenciaNotificacaoRepository;
import br.com.avia.avia_api.repository.ProjetoRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
public class NotificacaoService {

    // criterio 7 da US032: exibicao inicial limitada a seis notificacoes
    static final int TAMANHO_PAGINA = 6;

    // limite da coluna notificacao.mensagem (V4__notificacoes_historico.sql)
    public static final int TAMANHO_MAXIMO_MENSAGEM = 500;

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

    public void notificarUsuarioMencionadoEmComentario(Usuario usuario, Long projetoId, Comentario comentario,
                                                       Usuario autor, Tarefa tarefa) {
        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(TipoNotificacao.MENCIONADO_COMENTARIO);
        notificacao.setComentario(comentario);
        notificacao.setAutor(autor);
        notificacao.setTarefa(tarefa);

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

    // ponto de entrada para ALERTA_SISTEMA e PROBLEMA_IDENTIFICADO (ainda sem chamadas no sistema)
    @Transactional
    public void notificarAlertaOuProblema(Usuario usuario, Long projetoId, TipoNotificacao tipo, String mensagem) {
        if (tipo != TipoNotificacao.ALERTA_SISTEMA && tipo != TipoNotificacao.PROBLEMA_IDENTIFICADO) {
            throw new IllegalArgumentException("Tipo inválido para alerta ou problema: " + tipo);
        }
        if (mensagem != null && mensagem.length() > TAMANHO_MAXIMO_MENSAGEM) {
            throw new IllegalArgumentException(
                    "Mensagem de alerta ou problema excede o limite de " + TAMANHO_MAXIMO_MENSAGEM + " caracteres");
        }

        Notificacao notificacao = new Notificacao();
        notificacao.setTipo(tipo);
        notificacao.setMensagem(mensagem);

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
            enviarNotificacaoEmTempoReal(usuario, projetoId, toResponseDTO(salva, acharProjeto(projetoId).getNome()));
        }
    }

    private boolean eventoLigado(Long usuarioId, Long projetoId, TipoNotificacao tipo) {
        Predicate<PreferenciaNotificacao> evento = switch (tipo) {
            case ADICIONADO_PROJETO, ALERTA_SISTEMA, PROBLEMA_IDENTIFICADO -> preferencia -> true;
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

        Runnable envio = () -> {
            // canal por projeto (ja existente): enviado, mas o front atual so assina o canal global abaixo
            messagingTemplate.convertAndSendToUser(emailUsuario, "/queue/projetos/" + projetoId + "/notificacoes", notificacao);
            // canal global: o botao de notificacoes nao depende de qual projeto esta aberto
            messagingTemplate.convertAndSendToUser(emailUsuario, "/queue/notificacoes", notificacao);
        };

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
        return converter(notificacaoProjetoUsuarioRepository
                .findByProjetoIdAndUsuarioEmailOrderByNotificacaoCriadoEmDesc(projetoId, emailUsuario));
    }

    @Transactional(readOnly = true)
    public Long contarNaoLidasDoProjeto(Long projetoId, String emailUsuario) {
        return notificacaoProjetoUsuarioRepository
                .countByProjetoIdAndUsuarioEmailAndLidaFalse(projetoId, emailUsuario);
    }

    @Transactional
    public void marcarComoLidaNoProjeto(Long projetoId, Long notificacaoProjetoUsuarioId, String emailUsuario) {
        NotificacaoProjetoUsuario notificacaoProjetoUsuario =
                notificacaoProjetoUsuarioRepository
                        .findByIdAndProjetoIdAndUsuarioEmail(notificacaoProjetoUsuarioId, projetoId, emailUsuario)
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Notificação não encontrada."));

        notificacaoProjetoUsuario.marcarLida();

        notificacaoProjetoUsuarioRepository.save(notificacaoProjetoUsuario);
    }

    // ------------------------------------------------- historico global (US032)

    @Transactional(readOnly = true)
    public NotificacaoPaginaResponseDTO listarHistorico(String emailUsuario, FiltroNotificacao filtro, int pagina) {
        int paginaSegura = Math.max(pagina, 0);

        Slice<NotificacaoProjetoUsuario> fatia = notificacaoProjetoUsuarioRepository.buscarHistorico(
                emailUsuario,
                filtro == FiltroNotificacao.NAO_LIDAS,
                filtro == FiltroNotificacao.MENCOES,
                TipoNotificacao.MENCIONADO_COMENTARIO,
                PageRequest.of(paginaSegura, TAMANHO_PAGINA));

        return new NotificacaoPaginaResponseDTO(converter(fatia.getContent()), paginaSegura, fatia.hasNext());
    }

    @Transactional(readOnly = true)
    public long contarNaoLidas(String emailUsuario) {
        return notificacaoProjetoUsuarioRepository.countByUsuarioEmailAndLidaFalse(emailUsuario);
    }

    @Transactional(readOnly = true)
    public NotificacaoInsightsResponseDTO obterInsights(String emailUsuario) {
        long total = 0;
        long mencoes = 0;
        long alertasSistema = 0;
        long problemas = 0;

        for (NotificacaoProjetoUsuarioRepository.ContagemPorTipo contagem
                : notificacaoProjetoUsuarioRepository.contarPorTipo(emailUsuario)) {
            long quantidade = contagem.getQuantidade();
            total += quantidade;

            if (contagem.getTipo() == null) {
                continue;
            }

            switch (contagem.getTipo()) {
                case MENCIONADO_COMENTARIO -> mencoes += quantidade;
                case ALERTA_SISTEMA -> alertasSistema += quantidade;
                case PROBLEMA_IDENTIFICADO -> problemas += quantidade;
                default -> { }
            }
        }

        List<NotificacaoProjetoUsuario> recentes = notificacaoProjetoUsuarioRepository
                .findTop5ByUsuarioEmailAndNotificacaoTipoOrderByNotificacaoCriadoEmDescIdDesc(
                        emailUsuario, TipoNotificacao.MENCIONADO_COMENTARIO);

        List<NotificacaoResponseDTO> mencoesRecentes = converter(recentes);

        // todas as mencoes do usuario, sem repetir autor (a lista de mencoesRecentes continua limitada a 5)
        List<PessoaRelacionadaDTO> pessoas = notificacaoProjetoUsuarioRepository
                .buscarAutoresDeMencoes(emailUsuario, TipoNotificacao.MENCIONADO_COMENTARIO).stream()
                .map(pessoa -> new PessoaRelacionadaDTO(pessoa.getId(), pessoa.getNome()))
                .toList();

        return new NotificacaoInsightsResponseDTO(
                total, mencoes, alertasSistema, problemas, pessoas, mencoesRecentes);
    }

    // marca como lidas as nao lidas do usuario; MENCOES restringe as mencoes, os demais filtros valem para todas
    @Transactional
    public int marcarTodasComoLidas(String emailUsuario, FiltroNotificacao filtro) {
        boolean somenteMencoes = filtro == FiltroNotificacao.MENCOES;

        return notificacaoProjetoUsuarioRepository.marcarNaoLidasComoLidas(
                emailUsuario, !somenteMencoes, TipoNotificacao.MENCIONADO_COMENTARIO);
    }

    @Transactional
    public void marcarComoLida(Long notificacaoProjetoUsuarioId, String emailUsuario) {
        NotificacaoProjetoUsuario notificacaoProjetoUsuario =
                notificacaoProjetoUsuarioRepository
                        .findByIdAndUsuarioEmail(notificacaoProjetoUsuarioId, emailUsuario)
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Notificação não encontrada."));

        // marcarLida() e idempotente; o dirty checking persiste a mudanca no commit
        notificacaoProjetoUsuario.marcarLida();
    }

    // ------------------------------------------------------------ conversao

    // resolve os nomes dos projetos de uma vez (1 query) em vez de uma busca por item
    private List<NotificacaoResponseDTO> converter(List<NotificacaoProjetoUsuario> itens) {
        Set<Long> projetoIds = itens.stream()
                .map(NotificacaoProjetoUsuario::getProjetoId)
                .collect(Collectors.toSet());

        Map<Long, String> nomesPorProjeto = projetoRepository.findAllById(projetoIds).stream()
                .collect(Collectors.toMap(Projeto::getId, Projeto::getNome));

        return itens.stream()
                .map(item -> toResponseDTO(item,
                        nomesPorProjeto.getOrDefault(item.getProjetoId(), "Projeto removido")))
                .toList();
    }

    private NotificacaoResponseDTO toResponseDTO(NotificacaoProjetoUsuario npu, String nomeProjeto) {
        Notificacao notificacao = npu.getNotificacao();
        Tarefa tarefa = notificacao.getTarefa();
        Usuario autor = notificacao.getAutor();

        return new NotificacaoResponseDTO(
                npu.getId(),
                notificacao.getTipo(),
                gerarMensagem(notificacao, nomeProjeto),
                notificacao.getTipo().getTitulo(),
                gerarDescricao(notificacao, nomeProjeto),
                nomeProjeto,
                npu.getLida(),
                notificacao.getCriadoEm(),
                npu.getProjetoId(),
                tarefa != null ? tarefa.getId() : null,
                tarefa != null ? tarefa.getNumeroNoProjeto() : null,
                autor != null ? autor.getId() : null,
                autor != null ? autor.getNome() : null
        );
    }

    private String gerarMensagem(Notificacao notificacao, String nomeProjeto) {
        Usuario autor = notificacao.getAutor();
        Tarefa tarefa = notificacao.getTarefa();

        return switch (notificacao.getTipo()) {
            case ADICIONADO_PROJETO -> "Você foi adicionado ao projeto " + nomeProjeto + ".";

            case RESPONSAVEL_TAREFA -> "Você foi adicionado como responsável por uma tarefa.";

            case MENCIONADO_COMENTARIO -> {
                String quem = autor != null ? autor.getNome() + " mencionou você" : "Você foi mencionado";
                String onde = tarefa != null
                        ? " em um comentário na tarefa #" + tarefa.getNumeroNoProjeto() + "."
                        : " em um comentário.";
                yield quem + onde;
            }

            case NOVO_COMENTARIO -> "Novo comentário em um card seu.";

            case MUDANCA_STATUS -> "Um card seu mudou de status.";

            case IMPEDIMENTO -> "Um card seu foi marcado como impedido.";

            case BLOQUEIO -> "Um card seu foi bloqueado por outro card.";

            case ALERTA_SISTEMA -> Objects.requireNonNullElse(notificacao.getMensagem(), "Alerta do sistema.");

            case PROBLEMA_IDENTIFICADO ->
                    Objects.requireNonNullElse(notificacao.getMensagem(), "Problema identificado.");
        };
    }

    private String gerarDescricao(Notificacao notificacao, String nomeProjeto) {
        return switch (notificacao.getTipo()) {
            case ADICIONADO_PROJETO -> "Você foi adicionado ao projeto " + nomeProjeto + ".";
            case RESPONSAVEL_TAREFA -> "Você foi atribuído a " + tituloDaTarefa(notificacao.getTarefa());
            case MENCIONADO_COMENTARIO, NOVO_COMENTARIO -> comecoDoComentario(notificacao.getComentario());
            case MUDANCA_STATUS -> rotulo(notificacao.getStatusAnterior()) + " -> " + rotulo(notificacao.getStatusAtual());
            case IMPEDIMENTO -> rotulo(notificacao.getStatusAnterior()) + " -> Impedido";
            case BLOQUEIO -> rotulo(notificacao.getStatusAnterior()) + " -> Bloqueado";
            case ALERTA_SISTEMA, PROBLEMA_IDENTIFICADO -> gerarMensagem(notificacao, nomeProjeto);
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
