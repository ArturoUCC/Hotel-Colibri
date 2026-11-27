package mx.hotelcolibri.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.entities.Reserva;

public record ReservaResponse(
        Long id,
        Long huespedId,
        Long habitacionId,
        LocalDate fechaEntrada,
        LocalDate fechaSalida,
        int numeroHuespedes,
        EstadoReserva estado,
        BigDecimal totalMxn) {

    public static ReservaResponse from(Reserva reserva) {
        return new ReservaResponse(reserva.getId(), reserva.getHuesped().getId(),
                reserva.getHabitacion().getId(), reserva.getFechaEntrada(),
                reserva.getFechaSalida(), reserva.getNumeroHuespedes(),
                reserva.getEstado(), reserva.getTotalMxn());
    }
}
