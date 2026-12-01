package br.com.avia.avia_api.repository;

import br.com.avia.avia_api.entity.PreferenciaNotificacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PreferenciaNotificacaoRepository extends JpaRepository<PreferenciaNotificacao, Long> {

    Optional<PreferenciaNotificacao> findByUsuarioIdAndProjetoIsNull(Long usuarioId);

    Optional<PreferenciaNotificacao> findByUsuarioIdAndProjetoId(Long usuarioId, Long projetoId);

    List<PreferenciaNotificacao> findByUsuarioIdAndProjetoIsNotNull(Long usuarioId);

    void deleteByUsuarioId(Long usuarioId);

    void deleteByUsuarioIdAndProjetoIsNotNull(Long usuarioId);

    void deleteByUsuarioIdAndProjetoId(Long usuarioId, Long projetoId);
}
