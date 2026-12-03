package mx.hotelcolibri.api.reservas;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import mx.hotelcolibri.api.clients.PagosSoapClient;
import mx.hotelcolibri.api.dto.FacturaRequest;
import mx.hotelcolibri.api.dto.PagarRequest;
import mx.hotelcolibri.api.errors.ReservaApiException;
import mx.hotelcolibri.api.models.*;
import mx.hotelcolibri.api.services.PagoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ws.client.WebServiceIOException;
import org.springframework.ws.soap.client.SoapFaultClientException;
import javax.xml.namespace.QName;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PagoServiceTest {
    private EntityManager em;
    private PagosSoapClient soap;
    private PagoService service;
    private Reserva reserva;

    @BeforeEach
    void iniciar() {
        em = mock(EntityManager.class);
        soap = mock(PagosSoapClient.class);
        Clock clock = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneId.of("America/Mexico_City"));
        service = new PagoService(em, soap, clock);
        reserva = new Reserva();
        ReflectionTestUtils.setField(reserva, "id", 9L);
        reserva.setEstado(EstadoReserva.PENDIENTE);
        reserva.setTotalMxn(new BigDecimal("5400.00"));
        reserva.setFechaEntrada(LocalDate.of(2026, 12, 3));
        reserva.setFechaSalida(LocalDate.of(2026, 12, 6));
        Habitacion habitacion = new Habitacion();
        ReflectionTestUtils.setField(habitacion, "id", 2L);
        Huesped huesped = new Huesped();
        ReflectionTestUtils.setField(huesped, "id", 3L);
        reserva.setHabitacion(habitacion);
        reserva.setHuesped(huesped);
        when(em.find(Reserva.class, 9L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(reserva);
    }

    @Test
    void pagoAprobadoConfirmaYGuardaReferencia() {
        when(soap.autorizar("RES-9", new BigDecimal("5400.00"), "MXN", "tok_aprobada"))
                .thenReturn("PAG-000001");
        var response = service.pagar(9L, new PagarRequest("tok_aprobada"));
        assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado());
        assertEquals("RES-9", reserva.getReferenciaPago());
        assertEquals("PAG-000001", response.folioPago());
        verify(em).flush();
    }

    @Test
    void repeticionNoLlamaOtraVezASoap() {
        reserva.setFolioPago("PAG-000001");
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        service.pagar(9L, new PagarRequest("tok_aprobada"));
        verifyNoInteractions(soap);
    }

    @Test
    void falloDeComunicacionNoConfirmaYPermiteReintento() {
        when(soap.autorizar(anyString(), any(), anyString(), anyString()))
                .thenThrow(new WebServiceIOException("timeout"));
        ReservaApiException exception = assertThrows(ReservaApiException.class,
                () -> service.pagar(9L, new PagarRequest("tok_aprobada")));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
        assertEquals(EstadoReserva.PENDIENTE, reserva.getEstado());
    }

    @Test
    void reintentoRecuperaAutorizacionPreviaSinNuevoFolio() {
        SoapFaultClientException duplicado = mock(SoapFaultClientException.class);
        when(duplicado.getFaultCode()).thenReturn(new QName("urn:test", "Client.PagoDuplicado"));
        when(soap.autorizar("RES-9", new BigDecimal("5400.00"), "MXN", "tok_aprobada"))
                .thenThrow(duplicado);
        when(soap.consultarPorReferencia("RES-9")).thenReturn("PAG-000001");
        when(soap.consultar("PAG-000001")).thenReturn("APROBADO");
        assertEquals("PAG-000001", service.pagar(9L,
                new PagarRequest("tok_aprobada")).folioPago());
        assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado());
        verify(soap).consultarPorReferencia("RES-9");
    }

    @Test
    void cancelarPagoConfirmadoExigeReembolsoSoap() {
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        reserva.setFolioPago("PAG-000001");
        when(soap.reembolsar("PAG-000001")).thenReturn(true);
        service.cancelar(9L);
        assertEquals(EstadoReserva.CANCELADA, reserva.getEstado());
        verify(soap).reembolsar("PAG-000001");
    }

    @Test
    void reembolsoNoConfirmadoConservaReservaConfirmada() {
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        reserva.setFolioPago("PAG-000001");
        when(soap.reembolsar("PAG-000001")).thenReturn(false);
        ReservaApiException exception = assertThrows(ReservaApiException.class,
                () -> service.cancelar(9L));
        assertEquals(HttpStatus.BAD_GATEWAY, exception.getStatus());
        assertEquals(EstadoReserva.CONFIRMADA, reserva.getEstado());
    }

    @Test
    void pagoRechazadoNoConfirmaReserva() {
        SoapFaultClientException rechazado = mock(SoapFaultClientException.class);
        when(rechazado.getFaultCode()).thenReturn(new QName("urn:test", "Client.PagoRechazado"));
        when(soap.autorizar(anyString(), any(), anyString(), eq("tok_rechazada")))
                .thenThrow(rechazado);
        ReservaApiException exception = assertThrows(ReservaApiException.class,
                () -> service.pagar(9L, new PagarRequest("tok_rechazada")));
        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, exception.getStatus());
        assertEquals(EstadoReserva.PENDIENTE, reserva.getEstado());
        assertNull(reserva.getFolioPago());
    }

    @Test
    void reintentoDeFacturaRecuperaFolioSoap() {
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        reserva.setFolioPago("PAG-000001");
        SoapFaultClientException duplicada = mock(SoapFaultClientException.class);
        when(duplicada.getFaultCode()).thenReturn(new QName("urn:test", "Client.FacturaDuplicada"));
        when(soap.facturar("PAG-000001", "XAXX010101000", "Cliente"))
                .thenThrow(duplicada);
        when(soap.consultarFactura("PAG-000001")).thenReturn("FAC-000001");
        assertEquals("FAC-000001", service.facturar(9L,
                new FacturaRequest("XAXX010101000", "Cliente")).folioFactura());
        verify(soap).consultarFactura("PAG-000001");
    }

    @Test
    void checkInYCheckOutSoloEnOrden() {
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        service.checkIn(9L);
        assertEquals(EstadoReserva.EN_CURSO, reserva.getEstado());
        service.checkOut(9L);
        assertEquals(EstadoReserva.FINALIZADA, reserva.getEstado());
    }

    @Test
    void facturaGuardaFolioYRechazaSegundaEmision() {
        reserva.setEstado(EstadoReserva.CONFIRMADA);
        reserva.setFolioPago("PAG-000001");
        when(soap.facturar("PAG-000001", "XAXX010101000", "Cliente"))
                .thenReturn("FAC-000001");
        assertEquals("FAC-000001", service.facturar(9L,
                new FacturaRequest("XAXX010101000", "Cliente")).folioFactura());
        assertEquals(HttpStatus.CONFLICT, assertThrows(ReservaApiException.class,
                () -> service.facturar(9L, new FacturaRequest("XAXX010101000", "Cliente"))).getStatus());
    }
}
