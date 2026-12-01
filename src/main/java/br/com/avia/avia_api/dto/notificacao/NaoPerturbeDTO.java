package br.com.avia.avia_api.dto.notificacao;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;

public record NaoPerturbeDTO(
        @NotNull(message = "Informe se o período de não perturbe está ativo")
        Boolean ativo,

        @JsonFormat(pattern = "HH:mm")
        LocalTime inicio,

        @JsonFormat(pattern = "HH:mm")
        LocalTime fim
) {
}
