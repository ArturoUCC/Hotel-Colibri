package mx.hotelcolibri.api.services;

import java.time.Clock;
import java.time.LocalDate;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import mx.hotelcolibri.api.clients.PagosSoapClient;
import mx.hotelcolibri.api.dto.*;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.models.EstadoReserva;
import mx.hotelcolibri.api.models.Reserva;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ws.client.WebServiceClientException;
import org.springframework.ws.soap.client.SoapFaultClientException;

@Service
public class PagoService {
    private final EntityManager entityManager;
    private final PagosSoapClient pagos;
    private final Clock clock;

    public PagoService(EntityManager entityManager, PagosSoapClient pagos, Clock clock) {
        this.entityManager = entityManager;
        this.pagos = pagos;
        this.clock = clock;
    }

    @Transactional
    public PagoResponse pagar(Long id, PagarRequest request) {
        Reserva reserva = buscarBloqueada(id);
        String referencia = "RES-" + id;
        if (reserva.getFolioPago() != null) {
            if (reserva.getEstado() == EstadoReserva.CANCELADA) {
                throw error(HttpStatus.CONFLICT, "Reserva cancelada", "No se puede volver a pagar.");
            }
            return respuestaPago(reserva, "APROBADO");
        }
        if (reserva.getEstado() != EstadoReserva.PENDIENTE) {
            throw error(HttpStatus.CONFLICT, "Estado inválido", "Solo se paga una reserva pendiente.");
        }
        String folio;
        try {
            folio = pagos.autorizar(referencia, reserva.getTotalMxn(), "MXN", request.tokenPrueba());
        } catch (SoapFaultClientException fault) {
            if (!"Client.PagoDuplicado".equals(codigo(fault))) {
                throw traducir(fault);
            }
            try {
                folio = pagos.consultarPorReferencia(referencia);
                if (!"APROBADO".equals(pagos.consultar(folio))) {
                    throw error(HttpStatus.CONFLICT, "Pago no aprobado", "La referencia no tiene un pago aprobado.");
                }
            } catch (WebServiceClientException exception) {
                throw error(HttpStatus.SERVICE_UNAVAILABLE, "Pagos no disponible",
                        "No se pudo reconciliar el pago; reintente con la misma reserva.");
            }
        } catch (WebServiceClientException exception) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Pagos no disponible",
                    "El estado del pago es incierto; reintente con la misma reserva.");
        }
        reserva.setReferenciaPago(referencia);
        reserva.setFolioPago(folio);
        reserva.setMonedaPagada("MXN");
        reserva.setMontoPagado(reserva.getTotalMxn());
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        entityManager.flush();
        return respuestaPago(reserva, "APROBADO");
    }

    @Transactional(readOnly = true)
    public PagoResponse consultarPago(Long id) {
        Reserva reserva = entityManager.find(Reserva.class, id);
        if (reserva == null) throw noExiste();
        if (reserva.getFolioPago() == null) throw error(HttpStatus.NOT_FOUND, "Pago inexistente", "La reserva no tiene pago.");
        try {
            return respuestaPago(reserva, pagos.consultar(reserva.getFolioPago()));
        } catch (WebServiceClientException exception) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Pagos no disponible", "No se pudo consultar el pago.");
        }
    }

    @Transactional
    public ReservaResponse cancelar(Long id) {
        Reserva reserva = buscarBloqueada(id);
        if (reserva.getEstado() == EstadoReserva.CANCELADA) {
            return ReservaResponse.from(reserva);
        }
        if (reserva.getEstado() != EstadoReserva.PENDIENTE && reserva.getEstado() != EstadoReserva.CONFIRMADA) {
            throw error(HttpStatus.CONFLICT, "Estado inválido", "Esta reserva ya no se puede cancelar.");
        }
        if (reserva.getEstado() == EstadoReserva.CONFIRMADA) {
            try {
                if (!pagos.reembolsar(reserva.getFolioPago())) {
                    throw error(HttpStatus.BAD_GATEWAY, "Reembolso no confirmado",
                            "Pagos no confirmó el reembolso; la reserva conserva su estado.");
                }
            } catch (SoapFaultClientException fault) {
                if (!"Client.PagoYaReembolsado".equals(codigo(fault))) {
                    throw traducir(fault);
                }
                try {
                    if (!"REEMBOLSADO".equals(pagos.consultar(reserva.getFolioPago()))) {
                        throw error(HttpStatus.CONFLICT, "Reembolso no confirmado", "El pago sigue aprobado.");
                    }
                } catch (WebServiceClientException exception) {
                    throw error(HttpStatus.SERVICE_UNAVAILABLE, "Pagos no disponible",
                            "No se pudo reconciliar el reembolso.");
                }
            } catch (WebServiceClientException exception) {
                throw error(HttpStatus.SERVICE_UNAVAILABLE, "Pagos no disponible",
                        "No se confirmó el reembolso; reintente la cancelación.");
            }
        }
        reserva.setEstado(EstadoReserva.CANCELADA);
        entityManager.flush();
        return ReservaResponse.from(reserva);
    }

    @Transactional
    public ReservaResponse checkIn(Long id) {
        Reserva reserva = buscarBloqueada(id);
        LocalDate hoy = LocalDate.now(clock);
        if (reserva.getEstado() != EstadoReserva.CONFIRMADA || hoy.isBefore(reserva.getFechaEntrada())
                || !hoy.isBefore(reserva.getFechaSalida())) {
            throw error(HttpStatus.CONFLICT, "Check-in no permitido", "La reserva debe estar confirmada y dentro de la estancia.");
        }
        reserva.setEstado(EstadoReserva.EN_CURSO);
        entityManager.flush();
        return ReservaResponse.from(reserva);
    }

    @Transactional
    public ReservaResponse checkOut(Long id) {
        Reserva reserva = buscarBloqueada(id);
        if (reserva.getEstado() != EstadoReserva.EN_CURSO) {
            throw error(HttpStatus.CONFLICT, "Check-out no permitido", "La reserva debe estar en curso.");
        }
        reserva.setEstado(EstadoReserva.FINALIZADA);
        entityManager.flush();
        return ReservaResponse.from(reserva);
    }

    @Transactional
    public FacturaResponse facturar(Long id, FacturaRequest request) {
        Reserva reserva = buscarBloqueada(id);
        if (reserva.getFolioPago() == null || reserva.getEstado() == EstadoReserva.CANCELADA) {
            throw error(HttpStatus.CONFLICT, "Pago no facturable", "Se necesita un pago aprobado y no reembolsado.");
        }
        if (reserva.getFolioFactura() != null) {
            throw error(HttpStatus.CONFLICT, "Factura duplicada", "La reserva ya tiene una factura.");
        }
        String folio;
        try {
            folio = pagos.facturar(reserva.getFolioPago(), request.rfc(), request.razonSocial());
        } catch (SoapFaultClientException fault) {
            if (!"Client.FacturaDuplicada".equals(codigo(fault))) throw traducir(fault);
            try {
                folio = pagos.consultarFactura(reserva.getFolioPago());
            } catch (WebServiceClientException exception) {
                throw error(HttpStatus.SERVICE_UNAVAILABLE, "Factura no conciliada", "Reintente la facturación.");
            }
        } catch (WebServiceClientException exception) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Facturación no disponible", "Reintente la facturación.");
        }
        reserva.setFolioFactura(folio);
        entityManager.flush();
        return new FacturaResponse(id, reserva.getFolioPago(), folio,
                "Comprobante simulado; no es una factura fiscal del SAT.");
    }

    private Reserva buscarBloqueada(Long id) {
        Reserva reserva = entityManager.find(Reserva.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (reserva == null) throw noExiste();
        return reserva;
    }

    private ReservaApiException noExiste() {
        return error(HttpStatus.NOT_FOUND, "Reserva no encontrada", "No existe la reserva solicitada.");
    }

    private PagoResponse respuestaPago(Reserva reserva, String estado) {
        return new PagoResponse(reserva.getId(), reserva.getReferenciaPago(), reserva.getFolioPago(),
                reserva.getMontoPagado(), reserva.getMonedaPagada(), estado, reserva.getEstado());
    }

    private static String codigo(SoapFaultClientException fault) {
        if (fault.getFaultCode() == null) return "";
        String code = fault.getFaultCode().getLocalPart();
        return code.substring(code.lastIndexOf(':') + 1);
    }

    private ReservaApiException traducir(SoapFaultClientException fault) {
        String code = codigo(fault);
        if (code.equals("Client.PagoRechazado")) return error(HttpStatus.UNPROCESSABLE_CONTENT,
                "Pago rechazado", "El token de prueba no aprobó el pago.");
        if (code.equals("Client.TokenInvalido") || code.equals("Client.MontoInvalido")
                || code.equals("Client.MonedaNoSoportada") || code.equals("Client.RfcInvalido")
                || code.equals("Client.RazonSocialInvalida")) return error(HttpStatus.BAD_REQUEST,
                "Datos inválidos", "El servicio SOAP rechazó los datos enviados.");
        return error(HttpStatus.BAD_GATEWAY, "Error SOAP Pagos", "No se completó la operación de pagos.");
    }

    private ReservaApiException error(HttpStatus status, String title, String detail) {
        return new ReservaApiException(status, title, detail);
    }
}
