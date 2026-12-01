package br.com.avia.avia_api.service;

import br.com.avia.avia_api.dto.notificacao.EntregaNotificacaoDTO;
import br.com.avia.avia_api.dto.notificacao.EventosNotificacaoDTO;
import br.com.avia.avia_api.dto.notificacao.NaoPerturbeDTO;
import br.com.avia.avia_api.dto.notificacao.PreferenciaNotificacaoRequestDTO;
import br.com.avia.avia_api.dto.notificacao.PreferenciaNotificacaoResponseDTO;
import br.com.avia.avia_api.entity.PreferenciaNotificacao;
import br.com.avia.avia_api.entity.Projeto;
import br.com.avia.avia_api.entity.ProjetoUsuario;
import br.com.avia.avia_api.entity.Usuario;
import br.com.avia.avia_api.exception.RequisicaoInvalidaException;
import br.com.avia.avia_api.exception.auth.UsuarioNaoEncontradoException;
import br.com.avia.avia_api.exception.permissao.PermissaoNegadaException;
import br.com.avia.avia_api.repository.PreferenciaNotificacaoRepository;
import br.com.avia.avia_api.repository.ProjetoUsuarioRepository;
import br.com.avia.avia_api.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PreferenciaNotificacaoService {

    private static final EventosNotificacaoDTO EVENTOS_PADRAO = new EventosNotificacaoDTO(true, true, true, true, true);

    private final PreferenciaNotificacaoRepository preferenciaRepository;
    private final UsuarioRepository usuarioRepository;
    private final ProjetoUsuarioRepository projetoUsuarioRepository;

    public PreferenciaNotificacaoService(PreferenciaNotificacaoRepository preferenciaRepository,
                                         UsuarioRepository usuarioRepository,
                                         ProjetoUsuarioRepository projetoUsuarioRepository) {
        this.preferenciaRepository = preferenciaRepository;
        this.usuarioRepository = usuarioRepository;
        this.projetoUsuarioRepository = projetoUsuarioRepository;
    }

    @Transactional(readOnly = true)
    public PreferenciaNotificacaoResponseDTO buscar(String emailUsuario, Long projetoId) {
        Usuario usuario = buscarUsuario(emailUsuario);
        Optional<PreferenciaNotificacao> geralSalva = preferenciaRepository.findByUsuarioIdAndProjetoIsNull(usuario.getId());
        PreferenciaNotificacao geral = geralSalva.orElseGet(() -> new PreferenciaNotificacao(usuario));

        if (projetoId == null) {
            return converterParaDTO(geral, null, geralSalva.isPresent(), eventosDe(geral));
        }

        buscarVinculo(projetoId, emailUsuario);
        Optional<PreferenciaNotificacao> excecao = preferenciaRepository.findByUsuarioIdAndProjetoId(usuario.getId(), projetoId);
        EventosNotificacaoDTO eventos = excecao.map(this::eventosDe).orElseGet(() -> eventosDe(geral));

        return converterParaDTO(geral, projetoId, excecao.isPresent(), eventos);
    }

    @Transactional
    public PreferenciaNotificacaoResponseDTO salvar(String emailUsuario, Long projetoId, PreferenciaNotificacaoRequestDTO dto) {
        if (projetoId == null) {
            salvarGlobal(emailUsuario, dto);
        } else {
            salvarProjeto(emailUsuario, projetoId, dto.eventos());
        }
        return buscar(emailUsuario, projetoId);
    }

    @Transactional
    public PreferenciaNotificacaoResponseDTO restaurarPadroes(String emailUsuario) {
        Usuario usuario = buscarUsuario(emailUsuario);
        preferenciaRepository.deleteByUsuarioId(usuario.getId());

        return buscar(emailUsuario, null);
    }

    // Salvar Todos os Projetos sobrescreve as exceções de cada projeto (fcrioteiro 5)
    private void salvarGlobal(String emailUsuario, PreferenciaNotificacaoRequestDTO dto) {
        validarNaoPerturbe(dto.naoPerturbe());
        Usuario usuario = buscarUsuario(emailUsuario);

        PreferenciaNotificacao geral = preferenciaRepository.findByUsuarioIdAndProjetoIsNull(usuario.getId())
                .orElseGet(() -> new PreferenciaNotificacao(usuario));
        aplicar(geral, dto);
        preferenciaRepository.save(geral);

        preferenciaRepository.deleteByUsuarioIdAndProjetoIsNotNull(usuario.getId());
    }

    // Se Todos os Projetos tinha eventos alterados, eles viram exceção de cada projeto
    // que ainda seguia o geral, e o geral volta a ter todos os eventos marcados (criterio 6)
    private void salvarProjeto(String emailUsuario, Long projetoId, EventosNotificacaoDTO eventos) {
        Projeto projeto = buscarVinculo(projetoId, emailUsuario).getProjeto();
        Usuario usuario = buscarUsuario(emailUsuario);

        Optional<PreferenciaNotificacao> geral = preferenciaRepository.findByUsuarioIdAndProjetoIsNull(usuario.getId());
        if (geral.isPresent() && !eventosDe(geral.get()).equals(EVENTOS_PADRAO)) {
            copiarGeralParaProjetosSemExcecao(usuario, geral.get(), projetoId);
            aplicarEventos(geral.get(), EVENTOS_PADRAO);
        }

        PreferenciaNotificacao excecao = preferenciaRepository.findByUsuarioIdAndProjetoId(usuario.getId(), projetoId)
                .orElseGet(() -> new PreferenciaNotificacao(usuario, projeto));
        aplicarEventos(excecao, eventos);
        preferenciaRepository.save(excecao);
    }

    private void copiarGeralParaProjetosSemExcecao(Usuario usuario, PreferenciaNotificacao geral, Long projetoEditadoId) {
        Set<Long> comExcecao = preferenciaRepository.findByUsuarioIdAndProjetoIsNotNull(usuario.getId()).stream()
                .map(p -> p.getProjeto().getId())
                .collect(Collectors.toSet());
        EventosNotificacaoDTO eventosGerais = eventosDe(geral);

        projetoUsuarioRepository.findProjetosByMembroId(usuario.getId()).stream()
                .filter(p -> !comExcecao.contains(p.getId()) && !p.getId().equals(projetoEditadoId))
                .forEach(p -> {
                    PreferenciaNotificacao copia = new PreferenciaNotificacao(usuario, p);
                    aplicarEventos(copia, eventosGerais);
                    preferenciaRepository.save(copia);
                });
    }

    private void validarNaoPerturbe(NaoPerturbeDTO naoPerturbe) {
        if (!naoPerturbe.ativo()) {
            return;
        }
        if (naoPerturbe.inicio() == null || naoPerturbe.fim() == null) {
            throw new RequisicaoInvalidaException("Informe o início e o fim do período de não perturbe.");
        }
        if (naoPerturbe.inicio().equals(naoPerturbe.fim())) {
            throw new RequisicaoInvalidaException("O início e o fim do período de não perturbe devem ser diferentes.");
        }
    }

    private void aplicar(PreferenciaNotificacao preferencia, PreferenciaNotificacaoRequestDTO dto) {
        aplicarEventos(preferencia, dto.eventos());

        preferencia.setEntregaEmail(dto.entrega().email());
        preferencia.setEntregaNavegador(dto.entrega().navegador());
        preferencia.setFrequencia(dto.frequencia());

        preferencia.setNaoPerturbeAtivo(dto.naoPerturbe().ativo());
        preferencia.setNaoPerturbeInicio(dto.naoPerturbe().inicio());
        preferencia.setNaoPerturbeFim(dto.naoPerturbe().fim());
    }

    private void aplicarEventos(PreferenciaNotificacao preferencia, EventosNotificacaoDTO eventos) {
        preferencia.setNovosComentarios(eventos.novosComentarios());
        preferencia.setMudancaStatus(eventos.mudancaStatus());
        preferencia.setMencoes(eventos.mencoes());
        preferencia.setAtribuicoes(eventos.atribuicoes());
        preferencia.setImpedimentos(eventos.impedimentos());
    }

    private PreferenciaNotificacaoResponseDTO converterParaDTO(PreferenciaNotificacao geral, Long projetoId,
                                                               boolean personalizado, EventosNotificacaoDTO eventos) {
        List<String> diferencas = projetoId == null ? List.of() : diferencas(eventos, eventosDe(geral));

        return new PreferenciaNotificacaoResponseDTO(
                projetoId,
                personalizado,
                eventos,
                new EntregaNotificacaoDTO(geral.getEntregaEmail(), geral.getEntregaNavegador()),
                geral.getFrequencia(),
                new NaoPerturbeDTO(geral.getNaoPerturbeAtivo(), geral.getNaoPerturbeInicio(), geral.getNaoPerturbeFim()),
                diferencas
        );
    }

    private List<String> diferencas(EventosNotificacaoDTO projeto, EventosNotificacaoDTO geral) {
        List<String> campos = new ArrayList<>();
        if (!Objects.equals(projeto.novosComentarios(), geral.novosComentarios())) campos.add("novosComentarios");
        if (!Objects.equals(projeto.mudancaStatus(), geral.mudancaStatus())) campos.add("mudancaStatus");
        if (!Objects.equals(projeto.mencoes(), geral.mencoes())) campos.add("mencoes");
        if (!Objects.equals(projeto.atribuicoes(), geral.atribuicoes())) campos.add("atribuicoes");
        if (!Objects.equals(projeto.impedimentos(), geral.impedimentos())) campos.add("impedimentos");
        return campos;
    }

    private EventosNotificacaoDTO eventosDe(PreferenciaNotificacao preferencia) {
        return new EventosNotificacaoDTO(
                preferencia.isNovosComentarios(),
                preferencia.isMudancaStatus(),
                preferencia.isMencoes(),
                preferencia.isAtribuicoes(),
                preferencia.isImpedimentos());
    }

    private ProjetoUsuario buscarVinculo(Long projetoId, String emailUsuario) {
        return projetoUsuarioRepository.findByProjetoIdAndUsuarioEmail(projetoId, emailUsuario)
                .orElseThrow(PermissaoNegadaException::new);
    }

    private Usuario buscarUsuario(String email) {
        return usuarioRepository.findByEmail(email).orElseThrow(UsuarioNaoEncontradoException::new);
    }
}
