package mx.hotelcolibri.api.controllers;

import java.time.LocalDate;
import java.util.List;

import mx.hotelcolibri.api.dto.HabitacionResponse;
import mx.hotelcolibri.api.services.ReservaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/habitaciones")
public class DisponibilidadController {

    private final ReservaService service;

    public DisponibilidadController(ReservaService service) {
        this.service = service;
    }

    @GetMapping("/disponibles")
    public List<HabitacionResponse> disponibles(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate entrada,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate salida,
            @RequestParam Integer huespedes) {
        return service.disponibles(entrada, salida, huespedes);
    }
}
