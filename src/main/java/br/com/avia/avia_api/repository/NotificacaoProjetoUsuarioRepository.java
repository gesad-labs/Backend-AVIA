package br.com.avia.avia_api.repository;

import br.com.avia.avia_api.entity.NotificacaoProjetoUsuario;
import br.com.avia.avia_api.enums.TipoNotificacao;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotificacaoProjetoUsuarioRepository extends JpaRepository<NotificacaoProjetoUsuario, Long> {

    // projecao usada no painel de insights (um GROUP BY em vez de 3 counts)
    interface ContagemPorTipo {
        TipoNotificacao getTipo();

        Long getQuantidade();
    }

    // ---------- endpoints por projeto (ja existiam) ----------
    // usam projetoId do proprio vinculo: notificacao.tarefa e null em varios tipos
    // (ex: ADICIONADO_PROJETO), entao filtrar por notificacao.tarefa.projetoId escondia essas notificacoes

    List<NotificacaoProjetoUsuario>
    findByProjetoIdAndUsuarioEmailOrderByNotificacaoCriadoEmDesc(Long projetoId, String emailUsuario);

    Long countByProjetoIdAndUsuarioEmailAndLidaFalse(Long projetoId, String emailUsuario);

    Optional<NotificacaoProjetoUsuario>
    findByIdAndProjetoIdAndUsuarioEmail(Long id, Long projetoId, String emailUsuario);

    // ---------- historico global do usuario (US032) ----------

    // Nenhum parametro e null de proposito (evita erro de tipo no Postgres com ":x is null").
    // Os fetches sao todos ToOne, entao a paginacao continua no banco (sem HHH000104).
    // Slice busca size+1 linhas e nao executa count(*): a tela so precisa saber se existe proxima pagina.
    @Query("""
            select npu from NotificacaoProjetoUsuario npu
            join fetch npu.notificacao n
            left join fetch n.autor
            left join fetch n.tarefa
            left join fetch n.comentario
            where npu.usuario.email = :email
              and (:somenteNaoLidas = false or npu.lida = false)
              and (:somenteMencoes = false or n.tipo = :mencao)
            order by n.criadoEm desc, npu.id desc
            """)
    Slice<NotificacaoProjetoUsuario> buscarHistorico(@Param("email") String email,
                                                     @Param("somenteNaoLidas") boolean somenteNaoLidas,
                                                     @Param("somenteMencoes") boolean somenteMencoes,
                                                     @Param("mencao") TipoNotificacao mencao,
                                                     Pageable pageable);

    long countByUsuarioEmailAndLidaFalse(String emailUsuario);

    @Query("""
            select n.tipo as tipo, count(npu) as quantidade
            from NotificacaoProjetoUsuario npu
            join npu.notificacao n
            where npu.usuario.email = :email
            group by n.tipo
            """)
    List<ContagemPorTipo> contarPorTipo(@Param("email") String email);

    @EntityGraph(attributePaths = {"notificacao", "notificacao.autor", "notificacao.tarefa", "notificacao.comentario"})
    List<NotificacaoProjetoUsuario>
    findTop5ByUsuarioEmailAndNotificacaoTipoOrderByNotificacaoCriadoEmDescIdDesc(String emailUsuario,
                                                                               TipoNotificacao tipo);

    Optional<NotificacaoProjetoUsuario> findByIdAndUsuarioEmail(Long id, String emailUsuario);
}
