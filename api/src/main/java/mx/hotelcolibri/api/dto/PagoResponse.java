package mx.hotelcolibri.api.dto;

import java.math.BigDecimal;
import mx.hotelcolibri.api.models.EstadoReserva;

public record PagoResponse(Long reservaId, String referencia, String folioPago,
        BigDecimal monto, String moneda, String estadoPago, EstadoReserva estadoReserva) {
}
