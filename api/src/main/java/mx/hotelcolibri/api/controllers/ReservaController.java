package mx.hotelcolibri.api.controllers;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import mx.hotelcolibri.api.dto.CotizacionResponse;
import mx.hotelcolibri.api.dto.ReservaRequest;
import mx.hotelcolibri.api.dto.ReservaResponse;
import mx.hotelcolibri.api.services.ReservaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reservas")
public class ReservaController {

    private final ReservaService service;

    public ReservaController(ReservaService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ReservaResponse> crear(@Valid @RequestBody ReservaRequest request) {
        ReservaResponse response = service.crear(request);
        return ResponseEntity.created(URI.create("/api/v1/reservas/" + response.id())).body(response);
    }

    @GetMapping
    public List<ReservaResponse> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public ReservaResponse consultar(@PathVariable Long id) {
        return service.consultar(id);
    }

    @GetMapping("/{id}/cotizacion")
    public CotizacionResponse cotizar(@PathVariable Long id, @RequestParam String moneda) {
        return service.cotizar(id, moneda);
    }

}
