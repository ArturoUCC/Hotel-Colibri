package mx.hotelcolibri.api.controllers;

import java.net.URI;

import jakarta.validation.Valid;
import mx.hotelcolibri.api.dto.HuespedRequest;
import mx.hotelcolibri.api.dto.HuespedResponse;
import mx.hotelcolibri.api.services.HuespedService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/huespedes")
public class HuespedController {

    private final HuespedService service;

    public HuespedController(HuespedService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<HuespedResponse> crear(@Valid @RequestBody HuespedRequest request) {
        HuespedResponse response = service.crear(request);
        return ResponseEntity.created(URI.create("/api/v1/huespedes/" + response.id())).body(response);
    }

    @GetMapping("/{id}")
    public HuespedResponse consultar(@PathVariable Long id) {
        return service.consultar(id);
    }
}
