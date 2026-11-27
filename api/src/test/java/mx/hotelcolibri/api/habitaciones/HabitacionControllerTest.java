package mx.hotelcolibri.api.habitaciones;

import mx.hotelcolibri.api.controllers.HabitacionController;
import mx.hotelcolibri.api.errors.HabitacionNoEncontradaException;
import mx.hotelcolibri.api.errors.HabitacionRestExceptionHandler;
import mx.hotelcolibri.api.errors.NumeroHabitacionDuplicadoException;
import mx.hotelcolibri.api.services.HabitacionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class HabitacionControllerTest {

    private HabitacionService service;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        service = mock(HabitacionService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new HabitacionController(service))
                .setControllerAdvice(new HabitacionRestExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void habitacionInexistenteDevuelve404() throws Exception {
        when(service.consultar(99L)).thenThrow(new HabitacionNoEncontradaException(99L));
        mvc.perform(get("/api/v1/habitaciones/99"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void numeroDuplicadoDevuelve409() throws Exception {
        when(service.crear(any())).thenThrow(new NumeroHabitacionDuplicadoException("101"));
        mvc.perform(post("/api/v1/habitaciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"101\",\"tipo\":\"SENCILLA\",\"capacidad\":1,\"precioNoche\":1200.00}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void datosInvalidosDevuelven400SinLlamarAlServicio() throws Exception {
        mvc.perform(post("/api/v1/habitaciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"101\",\"tipo\":\"SENCILLA\",\"capacidad\":0,\"precioNoche\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(service);
    }

    @Test
    void tipoDesconocidoDevuelve400() throws Exception {
        mvc.perform(post("/api/v1/habitaciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"101\",\"tipo\":\"PRESIDENCIAL\",\"capacidad\":1,\"precioNoche\":1200.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(service);
    }
}
