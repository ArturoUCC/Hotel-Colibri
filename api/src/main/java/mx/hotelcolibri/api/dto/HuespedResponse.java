package mx.hotelcolibri.api.dto;

import mx.hotelcolibri.api.entities.Huesped;

public record HuespedResponse(Long id, String nombre, String correo, String telefono) {

    public static HuespedResponse from(Huesped huesped) {
        return new HuespedResponse(huesped.getId(), huesped.getNombre(),
                huesped.getCorreo(), huesped.getTelefono());
    }
}
