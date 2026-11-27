package mx.hotelcolibri.api.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReservaRequest(
        @NotNull @Positive Long huespedId,
        @NotNull @Positive Long habitacionId,
        @NotNull LocalDate fechaEntrada,
        @NotNull LocalDate fechaSalida,
        @NotNull @Positive Integer numeroHuespedes) {
}
