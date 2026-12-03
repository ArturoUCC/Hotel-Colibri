"""Servicio SOAP independiente de pagos y facturación simulados.

Los datos de producción se guardan en SQLite para sobrevivir reinicios.
No se guardan tokens ni datos de tarjetas.
"""

import re
import json
import os
import sqlite3
from decimal import Decimal as DecimalValue
from pathlib import Path
from threading import RLock
from wsgiref.simple_server import make_server

from spyne import Application, Boolean, Decimal, Fault, ServiceBase, Unicode, rpc
from spyne.protocol.soap import Soap11
from spyne.server.wsgi import WsgiApplication


MONEDAS = frozenset({"MXN", "USD", "EUR", "CAD"})
RFC = re.compile(r"^[A-ZÑ]{3,4}[0-9]{6}[A-Z0-9]{3}$")


class AlmacenPagos:
    """Mantiene cada cambio de estado y asignación de folio bajo un mismo bloqueo."""

    def __init__(self, db_path=None):
        self._lock = RLock()
        self._db = None
        if db_path is not None:
            self._db = sqlite3.connect(str(db_path), check_same_thread=False)
            self._db.execute("CREATE TABLE IF NOT EXISTS estado (id INTEGER PRIMARY KEY CHECK(id=1), datos TEXT NOT NULL)")
            self._db.commit()
        self._pagos = {}
        self._referencias = {}
        self._facturas = {}
        self._siguiente_pago = 1
        self._siguiente_factura = 1
        self._cargar()

    def _cargar(self):
        if self._db is None:
            return
        row = self._db.execute("SELECT datos FROM estado WHERE id=1").fetchone()
        if row is None:
            return
        data = json.loads(row[0])
        self._pagos = data["pagos"]
        for pago in self._pagos.values():
            pago["monto"] = DecimalValue(pago["monto"])
        self._referencias = data["referencias"]
        self._facturas = data["facturas"]
        self._siguiente_pago = data["siguiente_pago"]
        self._siguiente_factura = data["siguiente_factura"]

    def cerrar(self):
        if self._db is not None:
            self._db.close()
            self._db = None

    def _guardar(self):
        if self._db is None:
            return
        data = {"pagos": self._pagos, "referencias": self._referencias,
                "facturas": self._facturas, "siguiente_pago": self._siguiente_pago,
                "siguiente_factura": self._siguiente_factura}
        try:
            with self._db:
                self._db.execute("INSERT INTO estado(id,datos) VALUES(1,?) "
                                 "ON CONFLICT(id) DO UPDATE SET datos=excluded.datos",
                                 (json.dumps(data, default=str),))
        except Exception:
            self._pagos.clear()
            self._referencias.clear()
            self._facturas.clear()
            self._siguiente_pago = 1
            self._siguiente_factura = 1
            self._cargar()
            raise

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
            self._guardar()
            return folio

    def consultar_referencia(self, referencia):
        with self._lock:
            folio = self._referencias.get(referencia)
            if folio is None:
                raise Fault("Client.PagoInexistente", "No existe pago para la referencia")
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
            self._guardar()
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
            self._guardar()
            return factura

    def consultar_factura(self, folio):
        with self._lock:
            factura = self._facturas.get(folio)
            if factura is None:
                raise Fault("Client.FacturaInexistente", "El pago no tiene factura")
            return factura["folio"]


almacen = AlmacenPagos(Path(os.environ.get(
    "HOTEL_PAGOS_DB", str(Path(__file__).with_name("pagos.sqlite3")))))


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

    @rpc(Unicode(min_occurs=1, nillable=False), _returns=Unicode)
    def consultarPagoPorReferencia(ctx, referencia):
        return almacen.consultar_referencia(referencia)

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

    @rpc(Unicode(min_occurs=1, nillable=False), _returns=Unicode)
    def consultarFacturaPorPago(ctx, folioPago):
        return almacen.consultar_factura(folioPago)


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
