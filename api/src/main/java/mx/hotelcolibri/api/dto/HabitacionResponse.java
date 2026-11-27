package mx.hotelcolibri.api.dto;

import java.math.BigDecimal;

import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.TipoHabitacion;

public record HabitacionResponse(
        Long id,
        String numero,
        TipoHabitacion tipo,
        int capacidad,
        BigDecimal precioNoche,
        boolean activa) {

    public static HabitacionResponse from(Habitacion habitacion) {
        return new HabitacionResponse(
                habitacion.getId(), habitacion.getNumero(), habitacion.getTipo(),
                habitacion.getCapacidad(), habitacion.getPrecioNoche(), habitacion.isActiva());
    }
}
