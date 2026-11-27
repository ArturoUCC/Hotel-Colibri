"""Servicio SOAP de conversion de divisas con tasas de prueba fijas."""

from decimal import Decimal as DecimalValue, ROUND_HALF_UP
from wsgiref.simple_server import make_server

from spyne import Application, Array, Decimal, Fault, ServiceBase, Unicode, rpc
from spyne.protocol.soap import Soap11
from spyne.server.wsgi import WsgiApplication


TASAS = {
    "MXN": DecimalValue("1.00"),
    "USD": DecimalValue("18.00"),
    "EUR": DecimalValue("21.00"),
    "CAD": DecimalValue("13.00"),
}


def _tasa(codigo):
    try:
        return TASAS[codigo]
    except KeyError:
        raise Fault("Client.MonedaNoSoportada", f"Moneda no soportada: {codigo}")


class DivisasService(ServiceBase):
    @rpc(_returns=Array(Unicode))
    def listarMonedas(ctx):
        return list(TASAS)

    @rpc(
        Unicode(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        _returns=Decimal(30, 6),
    )
    def obtenerTipoCambio(ctx, origen, destino):
        return (_tasa(origen) / _tasa(destino)).quantize(
            DecimalValue("0.000001"), rounding=ROUND_HALF_UP
        )

    @rpc(
        Decimal(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        Unicode(min_occurs=1, nillable=False),
        _returns=Decimal(30, 2),
    )
    def convertir(ctx, monto, origen, destino):
        if monto <= 0:
            raise Fault("Client.MontoInvalido", "El monto debe ser mayor que cero")

        return (monto * _tasa(origen) / _tasa(destino)).quantize(
            DecimalValue("0.01"), rounding=ROUND_HALF_UP
        )


application = Application(
    [DivisasService],
    tns="http://hotelcolibri.mx/divisas",
    name="Divisas",
    in_protocol=Soap11(validator="lxml"),
    out_protocol=Soap11(),
)

wsgi_application = WsgiApplication(application)


if __name__ == "__main__":
    with make_server("localhost", 8001, wsgi_application) as server:
        print("Servicio Divisas: http://localhost:8001/?wsdl")
        server.serve_forever()
