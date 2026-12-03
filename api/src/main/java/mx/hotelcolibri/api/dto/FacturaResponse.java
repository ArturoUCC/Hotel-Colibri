package mx.hotelcolibri.api.dto;

public record FacturaResponse(Long reservaId, String folioPago, String folioFactura,
        String aviso) {
}
