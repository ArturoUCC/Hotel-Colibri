package mx.hotelcolibri.api.reservas;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import mx.hotelcolibri.api.clients.DivisasSoapClient;
import mx.hotelcolibri.api.dto.CotizacionResponse;
import mx.hotelcolibri.api.dto.ReservaRequest;
import mx.hotelcolibri.api.dto.ReservaResponse;
import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.Huesped;
import mx.hotelcolibri.api.entities.Reserva;
import mx.hotelcolibri.api.entities.TipoHabitacion;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.repositories.HuespedRepository;
import mx.hotelcolibri.api.repositories.ReservaRepository;
import mx.hotelcolibri.api.services.ReservaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ws.client.WebServiceIOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReservaServiceTest {

    private static final LocalDate ENTRADA = LocalDate.of(2026, 12, 1);
    private static final LocalDate SALIDA = LocalDate.of(2026, 12, 4);

    private ReservaRepository reservas;
    private HuespedRepository huespedes;
    private EntityManager entityManager;
    private DivisasSoapClient divisas;
    private ReservaService service;
    private Habitacion habitacion;
    private Huesped huesped;

    @BeforeEach
    void preparar() {
        reservas = mock(ReservaRepository.class);
        huespedes = mock(HuespedRepository.class);
        entityManager = mock(EntityManager.class);
        divisas = mock(DivisasSoapClient.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"),
                ZoneId.of("America/Mexico_City"));
        service = new ReservaService(reservas, huespedes, entityManager, divisas, clock);

        habitacion = new Habitacion();
        ReflectionTestUtils.setField(habitacion, "id", 102L);
        habitacion.setNumero("102");
        habitacion.setTipo(TipoHabitacion.DOBLE);
        habitacion.setCapacidad(2);
        habitacion.setPrecioNoche(new BigDecimal("1800.00"));
        habitacion.setActiva(true);

        huesped = new Huesped();
        ReflectionTestUtils.setField(huesped, "id", 7L);
        huesped.setNombre("Ana López");
        huesped.setCorreo("ana@example.com");
        huesped.setTelefono("5551234567");
    }

    @Test
    void crearReservaCalculaTresNochesYTotal() {
        prepararGuardado();
        ReservaResponse response = service.crear(solicitud(ENTRADA, SALIDA, 2));

        assertEquals(3L, java.time.temporal.ChronoUnit.DAYS.between(
                response.fechaEntrada(), response.fechaSalida()));
        assertEquals(new BigDecimal("5400.00"), response.totalMxn());
        assertEquals(EstadoReserva.PENDIENTE, response.estado());
        assertEquals(1L, response.id());
        var order = inOrder(entityManager, reservas);
        order.verify(entityManager).find(Habitacion.class, 102L, LockModeType.PESSIMISTIC_WRITE);
        order.verify(reservas).existeTraslape(102L, ENTRADA, SALIDA, EstadoReserva.CANCELADA);
    }

    @Test
    void rechazarFechasInvalidas() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.crear(solicitud(
                LocalDate.of(2026, 11, 26), SALIDA, 2)));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.crear(solicitud(ENTRADA, ENTRADA, 2)));
        verifyNoInteractions(entityManager);
    }

    @Test
    void rechazarCapacidadExcedida() {
        when(entityManager.find(Habitacion.class, 102L, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(habitacion);
        assertStatus(HttpStatus.UNPROCESSABLE_CONTENT,
                () -> service.crear(solicitud(ENTRADA, SALIDA, 3)));
        verifyNoInteractions(reservas);
    }

    @Test
    void rechazarHabitacionInactiva() {
        habitacion.setActiva(false);
        when(entityManager.find(Habitacion.class, 102L, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(habitacion);
        assertStatus(HttpStatus.UNPROCESSABLE_CONTENT,
                () -> service.crear(solicitud(ENTRADA, SALIDA, 2)));
    }

    @Test
    void rechazarTraslape() {
        when(entityManager.find(Habitacion.class, 102L, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(habitacion);
        when(huespedes.findById(7L)).thenReturn(Optional.of(huesped));
        when(reservas.existeTraslape(102L, ENTRADA, SALIDA, EstadoReserva.CANCELADA))
                .thenReturn(true);
        assertStatus(HttpStatus.CONFLICT, () -> service.crear(solicitud(ENTRADA, SALIDA, 2)));
    }

    @Test
    void permiteComenzarElDiaDeSalidaAnterior() {
        prepararGuardado();
        LocalDate nuevaSalida = SALIDA.plusDays(2);
        ReservaResponse response = service.crear(solicitud(SALIDA, nuevaSalida, 2));
        assertEquals(SALIDA, response.fechaEntrada());
        verify(reservas).existeTraslape(102L, SALIDA, nuevaSalida, EstadoReserva.CANCELADA);
    }

    @Test
    void consultarDisponibilidadUsaFechasYCapacidad() {
        when(reservas.encontrarHabitacionesDisponibles(ENTRADA, SALIDA, 2,
                EstadoReserva.CANCELADA)).thenReturn(List.of(habitacion));
        var disponibles = service.disponibles(ENTRADA, SALIDA, 2);
        assertEquals(1, disponibles.size());
        assertEquals("102", disponibles.get(0).numero());
        assertTrue(disponibles.get(0).activa());
    }

    @Test
    void cotizaTotalAlmacenadoMedianteSoap() {
        Reserva reserva = reservaGuardada();
        when(reservas.findById(1L)).thenReturn(Optional.of(reserva));
        when(divisas.convertir(new BigDecimal("5400.00"), "MXN", "USD"))
                .thenReturn(new BigDecimal("300.00"));
        CotizacionResponse quote = service.cotizar(1L, "USD");
        assertEquals(new BigDecimal("5400.00"), quote.totalOriginal());
        assertEquals(new BigDecimal("300.00"), quote.montoConvertido());
        assertEquals("MXN", quote.monedaOriginal());
        assertEquals("USD", quote.monedaSolicitada());
        verify(divisas).convertir(new BigDecimal("5400.00"), "MXN", "USD");
    }

    @Test
    void reservaInexistenteDevuelve404() {
        when(reservas.findById(99L)).thenReturn(Optional.empty());
        assertStatus(HttpStatus.NOT_FOUND, () -> service.consultar(99L));
    }

    @Test
    void falloDeComunicacionSoapDevuelve502() {
        when(reservas.findById(1L)).thenReturn(Optional.of(reservaGuardada()));
        when(divisas.convertir(any(), any(), any()))
                .thenThrow(new WebServiceIOException("connection refused"));
        assertStatus(HttpStatus.BAD_GATEWAY, () -> service.cotizar(1L, "USD"));
    }

    private void prepararGuardado() {
        when(entityManager.find(Habitacion.class, 102L, LockModeType.PESSIMISTIC_WRITE))
                .thenReturn(habitacion);
        when(huespedes.findById(7L)).thenReturn(Optional.of(huesped));
        when(reservas.saveAndFlush(any(Reserva.class))).thenAnswer(call -> {
            Reserva reserva = call.getArgument(0);
            ReflectionTestUtils.setField(reserva, "id", 1L);
            return reserva;
        });
    }

    private ReservaRequest solicitud(LocalDate entrada, LocalDate salida, int cantidad) {
        return new ReservaRequest(7L, 102L, entrada, salida, cantidad);
    }

    private Reserva reservaGuardada() {
        Reserva reserva = new Reserva();
        ReflectionTestUtils.setField(reserva, "id", 1L);
        reserva.setHuesped(huesped);
        reserva.setHabitacion(habitacion);
        reserva.setFechaEntrada(ENTRADA);
        reserva.setFechaSalida(SALIDA);
        reserva.setNumeroHuespedes(2);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setTotalMxn(new BigDecimal("5400.00"));
        return reserva;
    }

    private void assertStatus(HttpStatus status, Runnable call) {
        ReservaApiException exception = assertThrows(ReservaApiException.class, call::run);
        assertEquals(status, exception.getStatus());
    }
}
