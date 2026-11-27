package mx.hotelcolibri.api.dto;

import jakarta.validation.constraints.NotNull;

public record EstadoHabitacionRequest(@NotNull Boolean activa) {
}
