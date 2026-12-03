package mx.hotelcolibri.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record FacturaRequest(
        @NotBlank @Pattern(regexp = "[A-ZÑ]{3,4}[0-9]{6}[A-Z0-9]{3}") String rfc,
        @NotBlank String razonSocial) {
}
