package mx.hotelcolibri.api.dto;

import jakarta.validation.constraints.NotBlank;

/** Solo admite tokens de simulación; nunca datos de una tarjeta real. */
public record PagarRequest(@NotBlank String tokenPrueba) {
}
