package br.com.avia.avia_api.repository;

import br.com.avia.avia_api.entity.NotificacaoProjetoUsuario;
import br.com.avia.avia_api.enums.TipoNotificacao;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    // o DTO le notificacao, autor, tarefa e comentario: busca tudo numa query so (evita N+1)
    @EntityGraph(attributePaths = {"notificacao", "notificacao.autor", "notificacao.tarefa", "notificacao.comentario"})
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

    // marca como lidas, em uma unica UPDATE, as notificacoes nao lidas do usuario (sempre filtrado pelo e-mail do JWT)
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificacaoProjetoUsuario npu set npu.lida = true
            where npu.lida = false
              and npu.usuario.id = (select u.id from Usuario u where u.email = :email)
              and (:todosOsTipos = true or npu.notificacao.id in
                     (select n.id from Notificacao n where n.tipo = :tipo))
            """)
    int marcarNaoLidasComoLidas(@Param("email") String email,
                                @Param("todosOsTipos") boolean todosOsTipos,
                                @Param("tipo") TipoNotificacao tipo);

    // autores distintos de TODAS as mencoes do usuario, da mencao mais recente para a mais antiga
    interface PessoaRelacionada {
        Long getId();

        String getNome();
    }

    @Query("""
            select a.id as id, a.nome as nome
            from NotificacaoProjetoUsuario npu
            join npu.notificacao n
            join n.autor a
            where npu.usuario.email = :email and n.tipo = :tipo
            group by a.id, a.nome
            order by max(n.criadoEm) desc, a.id
            """)
    List<PessoaRelacionada> buscarAutoresDeMencoes(@Param("email") String email, @Param("tipo") TipoNotificacao tipo);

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
