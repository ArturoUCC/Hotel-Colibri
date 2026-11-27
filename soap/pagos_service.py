"""Servicio SOAP independiente de pagos y facturación simulados.

Los datos viven solo en memoria y se pierden al reiniciar el proceso.
No se guardan tokens ni datos de tarjetas.
"""

import re
from decimal import Decimal as DecimalValue
from threading import RLock
from wsgiref.simple_server import make_server

from spyne import Application, Boolean, Decimal, Fault, ServiceBase, Unicode, rpc
from spyne.protocol.soap import Soap11
from spyne.server.wsgi import WsgiApplication


MONEDAS = frozenset({"MXN", "USD", "EUR", "CAD"})
RFC = re.compile(r"^[A-ZÑ]{3,4}[0-9]{6}[A-Z0-9]{3}$")


class AlmacenPagos:
    """Mantiene cada cambio de estado y asignación de folio bajo un mismo bloqueo."""

    def __init__(self):
        self._lock = RLock()
        self._pagos = {}
        self._referencias = {}
        self._facturas = {}
        self._siguiente_pago = 1
        self._siguiente_factura = 1

    def autorizar(self, referencia, monto, moneda, token):
        if monto is None or not DecimalValue(monto).is_finite() or monto <= 0:
            raise Fault("Client.MontoInvalido", "El monto debe ser mayor que cero")
        if moneda not in MONEDAS:
            raise Fault("Client.MonedaNoSoportada", "Moneda no soportada")
        if token not in {"tok_aprobada", "tok_fondos_insuficientes", "tok_rechazada"}:
            raise Fault("Client.TokenInvalido", "Token de prueba inválido")
        if not referencia or not referencia.strip():
            raise Fault("Client.ReferenciaInvalida", "La referencia es obligatoria")

        with self._lock:
            if referencia in self._referencias:
                raise Fault("Client.PagoDuplicado", "La referencia ya tiene un pago aprobado")
            if token != "tok_aprobada":
                raise Fault("Client.PagoRechazado", "El pago fue rechazado")

            folio = f"PAG-{self._siguiente_pago:06d}"
            self._siguiente_pago += 1
            self._pagos[folio] = {
                "referencia": referencia,
                "monto": DecimalValue(monto),
                "moneda": moneda,
                "estado": "APROBADO",
            }
            self._referencias[referencia] = folio
            return folio

    def consultar(self, folio):
        with self._lock:
            pago = self._pagos.get(folio)
            if pago is None:
                raise Fault("Client.PagoInexistente", "El pago no existe")
            return pago["estado"]

    def reembolsar(self, folio):
        with self._lock:
            pago = self._pagos.get(folio)
            if pago is None:
                raise Fault("Client.PagoInexistente", "El pago no existe")
            if pago["estado"] == "REEMBOLSADO":
                raise Fault("Client.PagoYaReembolsado", "El pago ya fue reembolsado")
            pago["estado"] = "REEMBOLSADO"
            return True

    def facturar(self, folio, rfc, razon_social):
        with self._lock:
            pago = self._pagos.get(folio)
            if pago is None:
                raise Fault("Client.PagoInexistente", "El pago no existe")
            if pago["estado"] != "APROBADO":
                raise Fault("Client.PagoNoFacturable", "Solo se facturan pagos aprobados")
            if not rfc or not RFC.fullmatch(rfc):
                raise Fault("Client.RfcInvalido", "RFC inválido")
            if not razon_social or not razon_social.strip():
                raise Fault("Client.RazonSocialInvalida", "La razón social es obligatoria")
            if folio in self._facturas:
                raise Fault("Client.FacturaDuplicada", "El pago ya tiene factura")

            factura = f"FAC-{self._siguiente_factura:06d}"
            self._siguiente_factura += 1
            self._facturas[folio] = {
                "folio": factura,
                "rfc": rfc,
                "razon_social": razon_social.strip(),
            }
            return factura


almacen = AlmacenPagos()


class PagosService(ServiceBase):
    @rpc(
        Unicode(min_occurs=1, nillable=False),
        Decimal(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        _returns=Unicode,
    )
    def autorizarPago(ctx, referencia, monto, moneda, tokenTarjeta):
        return almacen.autorizar(referencia, monto, moneda, tokenTarjeta)

    @rpc(Unicode(min_occurs=1, nillable=False), _returns=Unicode)
    def consultarPago(ctx, folioPago):
        return almacen.consultar(folioPago)

    @rpc(Unicode(min_occurs=1, nillable=False), _returns=Boolean)
    def reembolsarPago(ctx, folioPago):
        return almacen.reembolsar(folioPago)

    @rpc(
        Unicode(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        _returns=Unicode,
    )
    def emitirFactura(ctx, folioPago, rfc, razonSocial):
        return almacen.facturar(folioPago, rfc, razonSocial)


application = Application(
    [PagosService],
    tns="http://hotelcolibri.mx/pagos",
    name="Pagos",
    in_protocol=Soap11(validator="lxml"),
    out_protocol=Soap11(),
)

wsgi_application = WsgiApplication(application)


if __name__ == "__main__":
    with make_server("localhost", 8002, wsgi_application) as server:
        print("Servicio Pagos: http://localhost:8002/?wsdl")
        server.serve_forever()
