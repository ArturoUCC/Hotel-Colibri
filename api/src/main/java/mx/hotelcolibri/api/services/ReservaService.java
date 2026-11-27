package mx.hotelcolibri.api.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import mx.hotelcolibri.api.clients.DivisasSoapClient;
import mx.hotelcolibri.api.dto.CotizacionResponse;
import mx.hotelcolibri.api.dto.HabitacionResponse;
import mx.hotelcolibri.api.dto.ReservaRequest;
import mx.hotelcolibri.api.dto.ReservaResponse;
import mx.hotelcolibri.api.entities.EstadoReserva;
import mx.hotelcolibri.api.entities.Habitacion;
import mx.hotelcolibri.api.entities.Huesped;
import mx.hotelcolibri.api.entities.Reserva;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.repositories.HuespedRepository;
import mx.hotelcolibri.api.repositories.ReservaRepository;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ws.client.WebServiceClientException;
import org.springframework.ws.soap.client.SoapFaultClientException;

@Service
public class ReservaService {

    private final ReservaRepository reservas;
    private final HuespedRepository huespedes;
    private final EntityManager entityManager;
    private final DivisasSoapClient divisas;
    private final Clock clock;

    public ReservaService(ReservaRepository reservas, HuespedRepository huespedes,
            EntityManager entityManager, DivisasSoapClient divisas, Clock clock) {
        this.reservas = reservas;
        this.huespedes = huespedes;
        this.entityManager = entityManager;
        this.divisas = divisas;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservaResponse crear(ReservaRequest request) {
        validarFechas(request.fechaEntrada(), request.fechaSalida());
        if (request.numeroHuespedes() == null || request.numeroHuespedes() <= 0
                || request.habitacionId() == null || request.huespedId() == null) {
            throw error(HttpStatus.BAD_REQUEST, "Datos inválidos", "Revise los identificadores y el número de huéspedes.");
        }

        // Primera lectura de BD: bloquea la habitación hasta confirmar o revertir la reserva.
        Habitacion habitacion = entityManager.find(
                Habitacion.class, request.habitacionId(), LockModeType.PESSIMISTIC_WRITE);
        if (habitacion == null) {
            throw error(HttpStatus.NOT_FOUND, "Habitación no encontrada", "No existe la habitación solicitada.");
        }
        if (!habitacion.isActiva()) {
            throw error(HttpStatus.UNPROCESSABLE_CONTENT, "Habitación inactiva", "La habitación no está activa.");
        }
        if (request.numeroHuespedes() > habitacion.getCapacidad()) {
            throw error(HttpStatus.UNPROCESSABLE_CONTENT, "Capacidad excedida",
                    "El número de huéspedes supera la capacidad de la habitación.");
        }

        Huesped huesped = huespedes.findById(request.huespedId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Huésped no encontrado",
                        "No existe el huésped solicitado."));
        if (reservas.existeTraslape(habitacion.getId(), request.fechaEntrada(),
                request.fechaSalida(), EstadoReserva.CANCELADA)) {
            throw error(HttpStatus.CONFLICT, "Fechas ocupadas",
                    "La habitación ya tiene una reserva no cancelada en esas fechas.");
        }

        long noches = ChronoUnit.DAYS.between(request.fechaEntrada(), request.fechaSalida());
        BigDecimal total = habitacion.getPrecioNoche().multiply(BigDecimal.valueOf(noches));
        if (total.precision() - total.scale() > 10) {
            throw error(HttpStatus.UNPROCESSABLE_CONTENT, "Total demasiado alto",
                    "El total excede el límite permitido.");
        }
        Reserva reserva = new Reserva();
        reserva.setHuesped(huesped);
        reserva.setHabitacion(habitacion);
        reserva.setFechaEntrada(request.fechaEntrada());
        reserva.setFechaSalida(request.fechaSalida());
        reserva.setNumeroHuespedes(request.numeroHuespedes());
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setTotalMxn(total);
        return ReservaResponse.from(reservas.saveAndFlush(reserva));
    }

    @Transactional(readOnly = true)
    public List<ReservaResponse> listar() {
        return reservas.findAll(Sort.by("id")).stream().map(ReservaResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ReservaResponse consultar(Long id) {
        return ReservaResponse.from(buscar(id));
    }

    @Transactional(readOnly = true)
    public List<HabitacionResponse> disponibles(LocalDate entrada, LocalDate salida, Integer numeroHuespedes) {
        validarFechas(entrada, salida);
        if (numeroHuespedes == null || numeroHuespedes <= 0) {
            throw error(HttpStatus.BAD_REQUEST, "Datos inválidos", "El número de huéspedes debe ser mayor que cero.");
        }
        return reservas.encontrarHabitacionesDisponibles(entrada, salida,
                numeroHuespedes, EstadoReserva.CANCELADA).stream()
                .map(HabitacionResponse::from).toList();
    }

    public CotizacionResponse cotizar(Long id, String moneda) {
        if (moneda == null || moneda.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "Moneda obligatoria", "Indique la moneda de la cotización.");
        }
        Reserva reserva = buscar(id);
        String destino = moneda.trim().toUpperCase(Locale.ROOT);
        try {
            BigDecimal convertido = divisas.convertir(reserva.getTotalMxn(), "MXN", destino);
            return new CotizacionResponse(reserva.getTotalMxn(), "MXN", convertido, destino);
        } catch (SoapFaultClientException exception) {
            throw exception;
        } catch (WebServiceClientException exception) {
            throw error(HttpStatus.BAD_GATEWAY, "Servicio de divisas no disponible",
                    "No fue posible obtener la cotización en este momento.");
        }
    }

    private Reserva buscar(Long id) {
        return reservas.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND,
                "Reserva no encontrada", "No existe la reserva solicitada."));
    }

    private void validarFechas(LocalDate entrada, LocalDate salida) {
        if (entrada == null || salida == null || entrada.isBefore(LocalDate.now(clock))
                || !salida.isAfter(entrada)) {
            throw error(HttpStatus.BAD_REQUEST, "Fechas inválidas",
                    "La entrada debe ser hoy o posterior y la salida posterior a la entrada.");
        }
    }

    private ReservaApiException error(HttpStatus status, String title, String detail) {
        return new ReservaApiException(status, title, detail);
    }
}
