package mx.hotelcolibri.api.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import mx.hotelcolibri.api.entities.TipoHabitacion;

public record HabitacionRequest(
        @NotBlank @Size(max = 10) String numero,
        @NotNull TipoHabitacion tipo,
        @NotNull @Min(1) Integer capacidad,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal precioNoche) {
}
