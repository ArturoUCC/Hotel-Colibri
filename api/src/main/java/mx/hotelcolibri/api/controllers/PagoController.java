package mx.hotelcolibri.api.controllers;

import jakarta.validation.Valid;
import mx.hotelcolibri.api.dto.*;
import mx.hotelcolibri.api.services.PagoService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reservas/{id}")
public class PagoController {
    private final PagoService service;

    public PagoController(PagoService service) {
        this.service = service;
    }

    @PostMapping("/pago")
    public PagoResponse pagar(@PathVariable Long id, @Valid @RequestBody PagarRequest request) {
        return service.pagar(id, request);
    }

    @GetMapping("/pago")
    public PagoResponse consultarPago(@PathVariable Long id) {
        return service.consultarPago(id);
    }

    @PostMapping("/cancelacion")
    public ReservaResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PostMapping("/check-in")
    public ReservaResponse checkIn(@PathVariable Long id) {
        return service.checkIn(id);
    }

    @PostMapping("/check-out")
    public ReservaResponse checkOut(@PathVariable Long id) {
        return service.checkOut(id);
    }

    @PostMapping("/factura")
    public FacturaResponse facturar(@PathVariable Long id, @Valid @RequestBody FacturaRequest request) {
        return service.facturar(id, request);
    }
}
