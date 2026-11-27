package mx.hotelcolibri.api.reservas;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.dto.ReservaRequest;
import mx.hotelcolibri.api.dto.ReservaResponse;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.Huesped;
import mx.hotelcolibri.api.entities.Reserva;
import mx.hotelcolibri.api.entities.TipoHabitacion;
import mx.hotelcolibri.api.repositories.HabitacionRepository;
import mx.hotelcolibri.api.repositories.HuespedRepository;
import mx.hotelcolibri.api.repositories.ReservaRepository;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.services.ReservaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:reservas;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ReservaRepositoryIntegrationTest {

    @Autowired private ReservaRepository reservas;
    @Autowired private HuespedRepository huespedes;
    @Autowired private HabitacionRepository habitaciones;
    @Autowired private ReservaService service;

    @BeforeEach
    void limpiar() {
        reservas.deleteAll();
        huespedes.deleteAll();
        habitaciones.deleteAll();
    }

    @Test
    void traslapesUsanIntervalosSemiabiertosYExcluyenCanceladas() {
        Habitacion habitacion = guardarHabitacion();
        Huesped huesped = guardarHuesped();
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        guardarReserva(habitacion, huesped, inicio, inicio.plusDays(3), EstadoReserva.PENDIENTE);
        guardarReserva(habitacion, huesped, inicio.plusDays(5), inicio.plusDays(7), EstadoReserva.CANCELADA);

        assertTrue(reservas.existeTraslape(habitacion.getId(), inicio.plusDays(1),
                inicio.plusDays(2), EstadoReserva.CANCELADA));
        assertFalse(reservas.existeTraslape(habitacion.getId(), inicio.plusDays(3),
                inicio.plusDays(4), EstadoReserva.CANCELADA));
        assertFalse(reservas.existeTraslape(habitacion.getId(), inicio.plusDays(5),
                inicio.plusDays(6), EstadoReserva.CANCELADA));
    }

    @Test
    void disponibilidadRespetaFechasCapacidadYEstado() {
        Habitacion habitacion = guardarHabitacion();
        Huesped huesped = guardarHuesped();
        LocalDate inicio = LocalDate.of(2026, 12, 1);
        guardarReserva(habitacion, huesped, inicio, inicio.plusDays(3), EstadoReserva.PENDIENTE);

        assertTrue(reservas.encontrarHabitacionesDisponibles(inicio.plusDays(1),
                inicio.plusDays(2), 2, EstadoReserva.CANCELADA).isEmpty());
        assertEquals(1, reservas.encontrarHabitacionesDisponibles(inicio.plusDays(3),
                inicio.plusDays(4), 2, EstadoReserva.CANCELADA).size());
        assertTrue(reservas.encontrarHabitacionesDisponibles(inicio.plusDays(3),
                inicio.plusDays(4), 3, EstadoReserva.CANCELADA).isEmpty());
    }

    @Test
    void dosSolicitudesSimultaneasSoloCreanUnaReserva() throws Exception {
        Habitacion habitacion = guardarHabitacion();
        Huesped huesped = guardarHuesped();
        LocalDate entrada = LocalDate.now().plusDays(30);
        ReservaRequest request = new ReservaRequest(huesped.getId(), habitacion.getId(),
                entrada, entrada.plusDays(3), 2);
        CountDownLatch preparados = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var primera = executor.submit(() -> intentarCrear(request, preparados, inicio));
            var segunda = executor.submit(() -> intentarCrear(request, preparados, inicio));
            assertTrue(preparados.await(5, TimeUnit.SECONDS));
            inicio.countDown();
            Object a = primera.get(10, TimeUnit.SECONDS);
            Object b = segunda.get(10, TimeUnit.SECONDS);
            assertTrue((a instanceof ReservaResponse && b instanceof ReservaApiException)
                    || (b instanceof ReservaResponse && a instanceof ReservaApiException));
            ReservaApiException conflicto = (ReservaApiException)
                    (a instanceof ReservaApiException ? a : b);
            assertEquals(HttpStatus.CONFLICT, conflicto.getStatus());
            assertEquals(1, reservas.count());
        } finally {
            inicio.countDown();
            executor.shutdownNow();
        }
    }

    private Object intentarCrear(ReservaRequest request,
            CountDownLatch preparados, CountDownLatch inicio) throws InterruptedException {
        preparados.countDown();
        inicio.await();
        try {
            return service.crear(request);
        } catch (ReservaApiException exception) {
            return exception;
        }
    }

    private Habitacion guardarHabitacion() {
        Habitacion habitacion = new Habitacion();
        habitacion.setNumero("102");
        habitacion.setTipo(TipoHabitacion.DOBLE);
        habitacion.setCapacidad(2);
        habitacion.setPrecioNoche(new BigDecimal("1800.00"));
        habitacion.setActiva(true);
        return habitaciones.saveAndFlush(habitacion);
    }

    private Huesped guardarHuesped() {
        Huesped huesped = new Huesped();
        huesped.setNombre("Ana López");
        huesped.setCorreo("ana@example.com");
        huesped.setTelefono("5551234567");
        return huespedes.saveAndFlush(huesped);
    }

    private void guardarReserva(Habitacion habitacion, Huesped huesped,
            LocalDate entrada, LocalDate salida, EstadoReserva estado) {
        Reserva reserva = new Reserva();
        reserva.setHabitacion(habitacion);
        reserva.setHuesped(huesped);
        reserva.setFechaEntrada(entrada);
        reserva.setFechaSalida(salida);
        reserva.setNumeroHuespedes(2);
        reserva.setEstado(estado);
        reserva.setTotalMxn(new BigDecimal("5400.00"));
        reservas.saveAndFlush(reserva);
    }
}
