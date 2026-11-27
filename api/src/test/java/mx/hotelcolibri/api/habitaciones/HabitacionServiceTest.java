package mx.hotelcolibri.api.habitaciones;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.Optional;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import mx.hotelcolibri.api.dto.HabitacionRequest;
import mx.hotelcolibri.api.dto.EstadoHabitacionRequest;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.TipoHabitacion;
import mx.hotelcolibri.api.errors.HabitacionNoEncontradaException;
import mx.hotelcolibri.api.errors.NumeroHabitacionDuplicadoException;
import mx.hotelcolibri.api.repositories.HabitacionRepository;
import mx.hotelcolibri.api.services.HabitacionService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HabitacionServiceTest {

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();

    private HabitacionRepository repository;
    private HabitacionService service;

    @BeforeEach
    void preparar() {
        repository = mock(HabitacionRepository.class);
        service = new HabitacionService(repository, VALIDATORS.getValidator());
    }

    @AfterAll
    static void cerrarValidador() {
        VALIDATORS.close();
    }

    @Test
    void consultarHabitacionInexistente() {
        when(repository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(HabitacionNoEncontradaException.class, () -> service.consultar(99L));
    }

    @Test
    void rechazarNumeroDuplicado() {
        when(repository.existsByNumero("101")).thenReturn(true);
        assertThrows(NumeroHabitacionDuplicadoException.class, () -> service.crear(solicitudValida()));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rechazarCapacidadYPrecioInvalidos() {
        HabitacionRequest request = new HabitacionRequest(
                "101", TipoHabitacion.SENCILLA, 0, new BigDecimal("0.00"));
        ConstraintViolationException exception = assertThrows(
                ConstraintViolationException.class, () -> service.crear(request));
        assertEquals(2, exception.getConstraintViolations().size());
        verifyNoInteractions(repository);
    }

    @Test
    void crearHabitacionActivaConDatosValidos() {
        when(repository.saveAndFlush(any(Habitacion.class))).thenAnswer(call -> call.getArgument(0));
        service.crear(solicitudValida());
        ArgumentCaptor<Habitacion> captor = ArgumentCaptor.forClass(Habitacion.class);
        verify(repository).saveAndFlush(captor.capture());
        assertTrue(captor.getValue().isActiva());
        assertEquals("101", captor.getValue().getNumero());
        assertEquals(new BigDecimal("1200.00"), captor.getValue().getPrecioNoche());
    }

    @Test
    void actualizarRechazaNumeroDeOtraHabitacion() {
        Habitacion habitacion = new Habitacion();
        habitacion.setNumero("101");
        when(repository.findById(1L)).thenReturn(Optional.of(habitacion));
        when(repository.existsByNumero("102")).thenReturn(true);
        HabitacionRequest request = new HabitacionRequest(
                "102", TipoHabitacion.DOBLE, 2, new BigDecimal("1800.00"));

        assertThrows(NumeroHabitacionDuplicadoException.class, () -> service.actualizar(1L, request));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void cambiarEstadoDesactivaHabitacion() {
        Habitacion habitacion = new Habitacion();
        habitacion.setActiva(true);
        when(repository.findById(1L)).thenReturn(Optional.of(habitacion));
        when(repository.saveAndFlush(any(Habitacion.class))).thenAnswer(call -> call.getArgument(0));

        service.cambiarEstado(1L, new EstadoHabitacionRequest(false));

        assertEquals(false, habitacion.isActiva());
        verify(repository).saveAndFlush(habitacion);
    }

    @Test
    void conflictoDeNumeroAlGuardarSeTraduceADuplicado() {
        SQLException mysqlDuplicate = new SQLException("Duplicate entry", "23000", 1062);
        when(repository.saveAndFlush(any(Habitacion.class)))
                .thenThrow(new DataIntegrityViolationException("constraint", mysqlDuplicate));

        assertThrows(NumeroHabitacionDuplicadoException.class, () -> service.crear(solicitudValida()));
    }

    private HabitacionRequest solicitudValida() {
        return new HabitacionRequest("101", TipoHabitacion.SENCILLA, 1, new BigDecimal("1200.00"));
    }
}
