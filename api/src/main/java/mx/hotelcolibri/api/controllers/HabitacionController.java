package mx.hotelcolibri.api.controllers;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import mx.hotelcolibri.api.dto.EstadoHabitacionRequest;
import mx.hotelcolibri.api.dto.HabitacionRequest;
import mx.hotelcolibri.api.dto.HabitacionResponse;
import mx.hotelcolibri.api.services.HabitacionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/habitaciones")
public class HabitacionController {

    private final HabitacionService service;

    public HabitacionController(HabitacionService service) {
        this.service = service;
    }

    @GetMapping
    public List<HabitacionResponse> listar() {
        return service.listar();
    }

    @GetMapping("/activas")
    public List<HabitacionResponse> listarActivas() {
        return service.listarActivas();
    }

    @GetMapping("/{id}")
    public HabitacionResponse consultar(@PathVariable Long id) {
        return service.consultar(id);
    }

    @PostMapping
    public ResponseEntity<HabitacionResponse> crear(@Valid @RequestBody HabitacionRequest request) {
        HabitacionResponse response = service.crear(request);
        return ResponseEntity.created(URI.create("/api/v1/habitaciones/" + response.id())).body(response);
    }

    @PutMapping("/{id}")
    public HabitacionResponse actualizar(@PathVariable Long id, @Valid @RequestBody HabitacionRequest request) {
        return service.actualizar(id, request);
    }

    @PatchMapping("/{id}/estado")
    public HabitacionResponse cambiarEstado(@PathVariable Long id,
            @Valid @RequestBody EstadoHabitacionRequest request) {
        return service.cambiarEstado(id, request);
    }
}
