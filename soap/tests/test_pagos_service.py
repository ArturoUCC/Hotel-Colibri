"""Pruebas SOAP reales en un puerto temporal, sin tocar los servicios activos."""

import concurrent.futures
import logging
import sys
import tempfile
import threading
import unittest
from decimal import Decimal
from pathlib import Path
from socketserver import ThreadingMixIn
from wsgiref.simple_server import WSGIServer, make_server

import requests
from lxml import etree
from zeep import Client
from zeep.exceptions import Fault as ZeepFault

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import pagos_service  # noqa: E402


class ServidorPruebas(ThreadingMixIn, WSGIServer):
    daemon_threads = True


class PagosSoapTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        logging.getLogger("spyne.application").setLevel(logging.CRITICAL)
        cls.server = make_server(
            "127.0.0.1", 0, pagos_service.wsgi_application,
            server_class=ServidorPruebas,
        )
        cls.base = f"http://127.0.0.1:{cls.server.server_port}/"
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()
        cls.client = Client(cls.base + "?wsdl")

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()
        cls.thread.join(timeout=3)

    def setUp(self):
        pagos_service.almacen = pagos_service.AlmacenPagos()

    def assert_fault(self, codigo, funcion, *args):
        with self.assertRaises(ZeepFault) as found:
            funcion(*args)
        self.assertEqual(found.exception.code.split(":")[-1], codigo)

    def aprobar(self, referencia="RES-1"):
        return self.client.service.autorizarPago(
            referencia, Decimal("5400.00"), "MXN", "tok_aprobada"
        )

    def test_wsdl_contrato(self):
        respuesta = requests.get(self.base + "?wsdl", timeout=5)
        self.assertEqual(respuesta.status_code, 200)
        root = etree.fromstring(respuesta.content)
        ns = {
            "wsdl": "http://schemas.xmlsoap.org/wsdl/",
            "xsd": "http://www.w3.org/2001/XMLSchema",
        }
        self.assertEqual(root.get("targetNamespace"), "http://hotelcolibri.mx/pagos")
        self.assertEqual(root.get("name"), "Pagos")
        operaciones = root.xpath("//wsdl:portType/wsdl:operation/@name", namespaces=ns)
        self.assertEqual(set(operaciones), {
            "autorizarPago", "consultarPago", "reembolsarPago", "emitirFactura",
            "consultarPagoPorReferencia", "consultarFacturaPorPago"
        })
        parametros = {
            "autorizarPago": {"referencia", "monto", "moneda", "tokenTarjeta"},
            "consultarPago": {"folioPago"},
            "reembolsarPago": {"folioPago"},
            "emitirFactura": {"folioPago", "rfc", "razonSocial"},
            "consultarPagoPorReferencia": {"referencia"},
            "consultarFacturaPorPago": {"folioPago"},
        }
        for operacion, nombres in parametros.items():
            for nombre in nombres:
                campos = root.xpath(
                    "//xsd:complexType[@name=$operacion]/xsd:sequence/xsd:element[@name=$nombre]",
                    namespaces=ns, operacion=operacion, nombre=nombre,
                )
                self.assertEqual(len(campos), 1, (operacion, nombre))
                # En XML Schema, minOccurs ausente equivale a 1.
                self.assertEqual(campos[0].get("minOccurs", "1"), "1")
                # nillable ausente equivale a false en XML Schema.
                self.assertEqual(campos[0].get("nillable", "false"), "false")
        tipos_monto = root.xpath(
            "//xsd:complexType[@name='autorizarPago']/xsd:sequence/"
            "xsd:element[@name='monto']/@type", namespaces=ns
        )
        tipos_reembolso = root.xpath(
            "//xsd:complexType[@name='reembolsarPagoResponse']/"
            "xsd:sequence/xsd:element/@type", namespaces=ns
        )
        self.assertEqual([tipo.split(":")[-1] for tipo in tipos_monto], ["decimal"])
        self.assertEqual([tipo.split(":")[-1] for tipo in tipos_reembolso], ["boolean"])
        for operacion in ("autorizarPago", "consultarPago", "emitirFactura",
                          "consultarPagoPorReferencia", "consultarFacturaPorPago"):
            tipos = root.xpath(
                "//xsd:complexType[@name=$respuesta]/xsd:sequence/xsd:element/@type",
                namespaces=ns, respuesta=operacion + "Response",
            )
            self.assertEqual([tipo.split(":")[-1] for tipo in tipos], ["string"])
        self.assertEqual(
            len(root.xpath("//wsdl:binding/*[local-name()='binding' and "
                           "namespace-uri()='http://schemas.xmlsoap.org/wsdl/soap/']", namespaces=ns)),
            1,
        )

    def test_aprobado_y_consulta(self):
        folio = self.aprobar()
        self.assertEqual(folio, "PAG-000001")
        self.assertEqual(self.client.service.consultarPago(folio), "APROBADO")
        self.assertEqual(self.client.service.consultarPagoPorReferencia("RES-1"), folio)

    def test_folios_secuenciales(self):
        self.assertEqual(self.aprobar("RES-1"), "PAG-000001")
        self.assertEqual(self.aprobar("RES-2"), "PAG-000002")

    def test_fondos_insuficientes(self):
        self.assert_fault("Client.PagoRechazado", self.client.service.autorizarPago,
                          "RES-1", Decimal("1.00"), "MXN", "tok_fondos_insuficientes")

    def test_tarjeta_rechazada(self):
        self.assert_fault("Client.PagoRechazado", self.client.service.autorizarPago,
                          "RES-1", Decimal("1.00"), "MXN", "tok_rechazada")

    def test_token_desconocido(self):
        self.assert_fault("Client.TokenInvalido", self.client.service.autorizarPago,
                          "RES-1", Decimal("1.00"), "MXN", "otro_token")

    def test_montos_invalidos(self):
        for monto in (Decimal("0"), Decimal("-1")):
            with self.subTest(monto=monto):
                self.assert_fault("Client.MontoInvalido", self.client.service.autorizarPago,
                                  "RES-1", monto, "MXN", "tok_aprobada")

    def test_moneda_no_soportada(self):
        self.assert_fault("Client.MonedaNoSoportada", self.client.service.autorizarPago,
                          "RES-1", Decimal("1.00"), "JPY", "tok_aprobada")

    def test_referencia_duplicada(self):
        self.aprobar()
        self.assert_fault("Client.PagoDuplicado", self.client.service.autorizarPago,
                          "RES-1", Decimal("1.00"), "MXN", "tok_aprobada")

    def test_pago_inexistente(self):
        self.assert_fault("Client.PagoInexistente", self.client.service.consultarPago,
                          "PAG-999999")
        self.assert_fault("Client.PagoInexistente", self.client.service.reembolsarPago,
                          "PAG-999999")
        self.assert_fault("Client.PagoInexistente", self.client.service.emitirFactura,
                          "PAG-999999", "XAXX010101000", "Prueba")

    def test_reembolso_y_reembolso_duplicado(self):
        folio = self.aprobar()
        self.assertIs(self.client.service.reembolsarPago(folio), True)
        self.assertEqual(self.client.service.consultarPago(folio), "REEMBOLSADO")
        self.assert_fault("Client.PagoYaReembolsado", self.client.service.reembolsarPago,
                          folio)

    def test_facturacion_y_factura_duplicada(self):
        folio = self.aprobar()
        self.assertEqual(
            self.client.service.emitirFactura(folio, "XAXX010101000", "Hotel Prueba"),
            "FAC-000001",
        )
        self.assertEqual(self.client.service.consultarFacturaPorPago(folio), "FAC-000001")
        self.assert_fault("Client.FacturaDuplicada", self.client.service.emitirFactura,
                          folio, "XAXX010101000", "Hotel Prueba")

    def test_rfc_invalido(self):
        folio = self.aprobar()
        self.assert_fault("Client.RfcInvalido", self.client.service.emitirFactura,
                          folio, "MAL", "Hotel Prueba")

    def test_pago_reembolsado_no_facturable(self):
        folio = self.aprobar()
        self.client.service.reembolsarPago(folio)
        self.assert_fault("Client.PagoNoFacturable", self.client.service.emitirFactura,
                          folio, "XAXX010101000", "Hotel Prueba")

    def test_concurrencia_una_referencia(self):
        def intentar():
            try:
                return self.client.service.autorizarPago(
                    "RES-1", Decimal("10.00"), "MXN", "tok_aprobada"
                )
            except ZeepFault as error:
                return error.code.split(":")[-1]

        with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
            resultados = list(pool.map(lambda _: intentar(), range(8)))
        self.assertEqual(resultados.count("PAG-000001"), 1)
        self.assertEqual(resultados.count("Client.PagoDuplicado"), 7)

    def test_concurrencia_una_factura(self):
        folio = self.aprobar()

        def intentar():
            try:
                return self.client.service.emitirFactura(
                    folio, "XAXX010101000", "Cliente de prueba"
                )
            except ZeepFault as error:
                return error.code.split(":")[-1]

        with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
            resultados = list(pool.map(lambda _: intentar(), range(8)))
        self.assertEqual(resultados.count("FAC-000001"), 1)
        self.assertEqual(resultados.count("Client.FacturaDuplicada"), 7)

    def test_persistencia_y_recuperacion_por_referencia(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "pagos.sqlite3"
            primero = pagos_service.AlmacenPagos(path)
            folio = primero.autorizar("RES-42", Decimal("5400.00"), "MXN", "tok_aprobada")
            self.assertEqual(folio, "PAG-000001")
            segundo = pagos_service.AlmacenPagos(path)
            self.assertEqual(segundo.consultar_referencia("RES-42"), folio)
            self.assertEqual(segundo.consultar(folio), "APROBADO")
            factura = segundo.facturar(folio, "XAXX010101000", "Cliente prueba")
            tercero = pagos_service.AlmacenPagos(path)
            self.assertEqual(tercero.consultar_factura(folio), factura)
            self.assertTrue(tercero.reembolsar(folio))
            cuarto = pagos_service.AlmacenPagos(path)
            self.assertEqual(cuarto.consultar(folio), "REEMBOLSADO")
            for instancia in (primero, segundo, tercero, cuarto):
                instancia.cerrar()


if __name__ == "__main__":
    unittest.main()
