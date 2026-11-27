package mx.hotelcolibri.api.dto;

import java.math.BigDecimal;

public record CotizacionResponse(
        BigDecimal totalOriginal,
        String monedaOriginal,
        BigDecimal montoConvertido,
        String monedaSolicitada) {
}
