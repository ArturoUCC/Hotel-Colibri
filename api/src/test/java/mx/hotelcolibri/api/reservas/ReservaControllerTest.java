package mx.hotelcolibri.api.reservas;

import java.math.BigDecimal;
import java.time.LocalDate;

import mx.hotelcolibri.api.controllers.DisponibilidadController;
import mx.hotelcolibri.api.controllers.HuespedController;
import mx.hotelcolibri.api.controllers.ReservaController;
import mx.hotelcolibri.api.dto.HuespedResponse;
import mx.hotelcolibri.api.dto.ReservaResponse;
import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.errors.ReservaRestExceptionHandler;
import mx.hotelcolibri.api.services.HuespedService;
import mx.hotelcolibri.api.services.ReservaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReservaControllerTest {

    private ReservaService reservas;
    private HuespedService huespedes;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        reservas = mock(ReservaService.class);
        huespedes = mock(HuespedService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new ReservaController(reservas),
                        new DisponibilidadController(reservas), new HuespedController(huespedes))
                .setControllerAdvice(new ReservaRestExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void crearReservaDevuelve201YLocation() throws Exception {
        when(reservas.crear(any())).thenReturn(new ReservaResponse(12L, 7L, 102L,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4),
                2, EstadoReserva.PENDIENTE, new BigDecimal("5400.00")));
        mvc.perform(post("/api/v1/reservas").contentType(MediaType.APPLICATION_JSON)
                        .content(solicitudValida()))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/reservas/12"))
                .andExpect(jsonPath("$.totalMxn").value(5400.00))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));
    }

    @Test
    void reservaInexistenteDevuelve404() throws Exception {
        when(reservas.consultar(99L)).thenThrow(new ReservaApiException(HttpStatus.NOT_FOUND,
                "Reserva no encontrada", "No existe la reserva solicitada."));
        mvc.perform(get("/api/v1/reservas/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void traslapeDevuelve409() throws Exception {
        when(reservas.crear(any())).thenThrow(new ReservaApiException(HttpStatus.CONFLICT,
                "Fechas ocupadas", "La habitación ya tiene una reserva no cancelada en esas fechas."));
        mvc.perform(post("/api/v1/reservas").contentType(MediaType.APPLICATION_JSON)
                        .content(solicitudValida()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void camposObligatoriosDevuelven400() throws Exception {
        mvc.perform(post("/api/v1/reservas").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"habitacionId\":102,\"fechaEntrada\":\"2026-12-01\",\"fechaSalida\":\"2026-12-04\",\"numeroHuespedes\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void cotizacionRequiereMoneda() throws Exception {
        mvc.perform(get("/api/v1/reservas/12/cotizacion"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void crearHuespedDevuelve201YLocation() throws Exception {
        when(huespedes.crear(any())).thenReturn(new HuespedResponse(
                7L, "Ana López", "ana@example.com", "5551234567"));
        mvc.perform(post("/api/v1/huespedes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana López\",\"correo\":\"ana@example.com\",\"telefono\":\"5551234567\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/huespedes/7"));
    }

    private String solicitudValida() {
        return "{\"huespedId\":7,\"habitacionId\":102,"
                + "\"fechaEntrada\":\"2026-12-01\",\"fechaSalida\":\"2026-12-04\","
                + "\"numeroHuespedes\":2}";
    }
}
