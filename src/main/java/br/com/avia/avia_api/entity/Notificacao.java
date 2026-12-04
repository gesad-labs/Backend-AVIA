package br.com.avia.avia_api.entity;

import br.com.avia.avia_api.enums.StatusTarefa;
import br.com.avia.avia_api.enums.TipoNotificacao;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "notificacoes")
@Getter
@Setter
@NoArgsConstructor
public class Notificacao {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    @Getter private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo")
    @Getter @Setter private TipoNotificacao tipo;

    @ManyToOne
    @JoinColumn(name = "tarefa_id")
    private Tarefa tarefa;

    @ManyToOne
    @JoinColumn(name = "comentario_id")
    private Comentario comentario;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_anterior")
    private StatusTarefa statusAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_atual")
    private StatusTarefa statusAtual;

    // quem gerou a notificacao (ex: quem mencionou). null quando vem do sistema.
    // guardado aqui (e nao derivado de comentarios) porque projeto_usuario pode ser apagado ao remover membro
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id")
    private Usuario autor;

    // texto livre, usado apenas por tipos sem dados estruturados (ALERTA_SISTEMA, PROBLEMA_IDENTIFICADO)
    @Column(name = "mensagem", length = 500)
    private String mensagem;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm = LocalDateTime.now();

    @PrePersist
    public void prePersist() {
        if (criadoEm == null) {
            criadoEm = LocalDateTime.now();
        }
    }
    
}
