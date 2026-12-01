package br.com.avia.avia_api.entity;

import br.com.avia.avia_api.enums.FrequenciaNotificacao;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalTime;

@Entity
@Table(name = "preferencias_notificacao")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PreferenciaNotificacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    @Setter(AccessLevel.NONE)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "projeto_id", updatable = false)
    @Setter(AccessLevel.NONE)
    private Projeto projeto;

    @Column(name = "novos_comentarios", nullable = false)
    private boolean novosComentarios = true;

    @Column(name = "mudanca_status", nullable = false)
    private boolean mudancaStatus = true;

    @Column(name = "mencoes", nullable = false)
    private boolean mencoes = true;

    @Column(name = "atribuicoes", nullable = false)
    private boolean atribuicoes = true;

    @Column(name = "impedimentos", nullable = false)
    private boolean impedimentos = true;

    @Column(name = "entrega_email")
    private Boolean entregaEmail = true;

    @Column(name = "entrega_navegador")
    private Boolean entregaNavegador = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "frequencia")
    private FrequenciaNotificacao frequencia = FrequenciaNotificacao.IMEDIATA;

    @Column(name = "nao_perturbe_ativo")
    private Boolean naoPerturbeAtivo = false;

    @Column(name = "nao_perturbe_inicio")
    private LocalTime naoPerturbeInicio;

    @Column(name = "nao_perturbe_fim")
    private LocalTime naoPerturbeFim;

    public PreferenciaNotificacao(Usuario usuario) {
        this.usuario = usuario;
    }

    public PreferenciaNotificacao(Usuario usuario, Projeto projeto) {
        this.usuario = usuario;
        this.projeto = projeto;
        this.entregaEmail = null;
        this.entregaNavegador = null;
        this.frequencia = null;
        this.naoPerturbeAtivo = null;
    }
}
