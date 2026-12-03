# Hotel Colibrí

La documentación de arquitectura, contratos, reglas y demostración está en
`docs/Proyecto_Final_SOAP_REST.md`. La colección actual es
`Hotel_Colibri_Final.postman_collection.json` (14 carpetas, 56 peticiones).
Sus ejemplos son ilustrativos; las operaciones de escritura no se ejecutaron
contra MySQL real durante esta actualización.

## Habitaciones

| Método | Ruta | Acción |
| --- | --- | --- |
| GET | `/api/v1/habitaciones` | Listar todas |
| GET | `/api/v1/habitaciones/{id}` | Consultar por ID |
| GET | `/api/v1/habitaciones/activas` | Listar activas |
| POST | `/api/v1/habitaciones` | Crear; inicia activa |
| PUT | `/api/v1/habitaciones/{id}` | Actualizar número, tipo, capacidad y precio |
| PATCH | `/api/v1/habitaciones/{id}/estado` | Activar o desactivar |

Ejemplo de creación (`POST /api/v1/habitaciones`):

```json
{"numero":"101","tipo":"SENCILLA","capacidad":1,"precioNoche":1200.00}
```

Ejemplo de actualización (`PUT /api/v1/habitaciones/1`):

```json
{"numero":"101","tipo":"DOBLE","capacidad":2,"precioNoche":1800.00}
```

Para cambiar el estado, enviar `{"activa":false}` o `{"activa":true}`.
Las respuestas incluyen `id`, `numero`, `tipo`, `capacidad`, `precioNoche` y `activa`.
Los errores de validación usan HTTP 400, una habitación inexistente usa 404 y un número duplicado usa 409.

Los scripts `api/src/main/resources/db/schema_habitaciones.sql` y
`api/src/main/resources/db/seed_habitaciones.sql` se ejecutan manualmente, en ese orden.

## Huéspedes y reservas

El documento `docs/Estado_Prototipo_40_50.md` describe el avance histórico reducido;
las rutas actuales se enumeran aquí.

Los scripts nuevos se revisan y ejecutan manualmente en este orden, después de crear
la tabla `habitacion`:

1. `api/src/main/resources/db/schema_huespedes.sql`
2. `api/src/main/resources/db/schema_reservas.sql`

| Método | Ruta | Acción |
| --- | --- | --- |
| POST | `/api/v1/huespedes` | Registrar huésped (201 y `Location`) |
| GET | `/api/v1/huespedes/{id}` | Consultar huésped |
| POST | `/api/v1/reservas` | Crear reserva (201 y `Location`) |
| GET | `/api/v1/reservas` | Listar reservas |
| GET | `/api/v1/reservas/{id}` | Consultar reserva |
| GET | `/api/v1/habitaciones/disponibles?entrada=2027-01-10&salida=2027-01-13&huespedes=2` | Consultar disponibilidad |
| GET | `/api/v1/reservas/{id}/cotizacion?moneda=USD` | Cotizar total mediante SOAP Divisas |
| GET | `/api/v1/divisas` | Listar monedas desde SOAP Divisas |
| GET | `/api/v1/divisas/convertir?monto=5400&origen=MXN&destino=USD` | Convertir monto mediante SOAP Divisas |
| POST | `/api/v1/reservas/{id}/pago` | Autorizar pago simulado y confirmar reserva |
| GET | `/api/v1/reservas/{id}/pago` | Consultar pago |
| POST | `/api/v1/reservas/{id}/cancelacion` | Cancelar; reembolsar si había pago |
| POST | `/api/v1/reservas/{id}/check-in` | Pasar a EN_CURSO |
| POST | `/api/v1/reservas/{id}/check-out` | Pasar a FINALIZADA |
| POST | `/api/v1/reservas/{id}/factura` | Emitir comprobante simulado |

Registrar un huésped (`POST /api/v1/huespedes`):

```json
{"nombre":"Ana López","correo":"ana@example.com","telefono":"5551234567"}
```

Crear una reserva (`POST /api/v1/reservas`), usando los IDs reales del huésped y
de la habitación 102; ajusta las fechas para que sean futuras:

```json
{"huespedId":1,"habitacionId":2,"fechaEntrada":"2027-01-10","fechaSalida":"2027-01-13","numeroHuespedes":2}
```

Si la habitación 102 cuesta 1800.00 MXN por noche, tres noches generan un
`totalMxn` de 5400.00. La conversión directa de divisas sigue disponible y,
con las tasas de prueba actuales, devuelve un `montoConvertido` de 300.00:

```json
{"montoOriginal":5400.00,"monedaOrigen":"MXN","monedaDestino":"USD","montoConvertido":300.00}
```

El servidor calcula el total; el cuerpo de creación no incluye precio ni total,
y cualquier valor extra de esos campos no se utiliza para calcular la reserva.
La entrada debe ser hoy o posterior, la salida debe ser posterior a la entrada,
y la cantidad de huéspedes no puede superar la capacidad de una habitación activa.
Las reservas `PENDIENTE` se bloquean entre entrada y salida; una nueva reserva puede
empezar el día de salida de otra. Las `CANCELADA` no bloquean fechas. Al crear una
reserva, el servidor bloquea la fila de la habitación durante la comprobación para
evitar duplicaciones por solicitudes simultáneas.

Los errores previstos usan `ProblemDetail`: 400 para datos o moneda inválidos, 404 para IDs
inexistentes, 409 para fechas ocupadas y 422 para capacidad excedida o habitación
inactiva. Un SOAP Fault desconocido devuelve 502.

El pago acepta **solo MXN** y un token académico: `{"tokenPrueba":"tok_aprobada"}`.
Los otros tokens de simulación son `tok_rechazada` y `tok_fondos_insuficientes`.
La reserva pasa de PENDIENTE a CONFIRMADA cuando Pagos SOAP aprueba. El servicio
usa la referencia estable `RES-{id}` para recuperar un folio si SOAP autorizó
pero MySQL falló antes de confirmar la transacción. Una reserva confirmada puede
cancelarse con reembolso; check-in exige fecha dentro de la estancia y check-out
exige EN_CURSO. Para facturar enviar
`{"rfc":"XAXX010101000","razonSocial":"Cliente de prueba"}`. El folio es
un comprobante **simulado**, no una factura fiscal del SAT.

Antes de iniciar Java sobre la base actual, revisar y ejecutar manualmente
`api/src/main/resources/db/migrate_final_reserva.sql`. No se ejecutó en MySQL.
El SOAP Pagos conserva datos en `soap/pagos.sqlite3`, archivo local ignorado por Git.
La garantía de idempotencia cubre reintentos y concurrencia dentro de la instancia
de demostración; no se ha probado despliegue de varias instancias Python ni fallo
de disco durante la escritura. La integración HTTP completa con MySQL real y ambos
servidores SOAP aún requiere una prueba de extremo a extremo.

## Servicio SOAP de Pagos y Facturación simulados

Servicio independiente en el puerto **8002**, con SOAP 1.1 y namespace
`http://hotelcolibri.mx/pagos`. Su contrato está en
`http://localhost:8002/?wsdl`. Se inicia desde la raíz del proyecto en CMD:

```cmd
soap\venv\Scripts\python.exe soap\pagos_service.py
```

| Operación | Parámetros | Respuesta |
| --- | --- | --- |
| `autorizarPago` | `referencia`, `monto`, `moneda`, `tokenTarjeta` | Folio `PAG-000001` si se aprueba |
| `consultarPago` | `folioPago` | `APROBADO` o `REEMBOLSADO` |
| `reembolsarPago` | `folioPago` | Booleano `true` |
| `emitirFactura` | `folioPago`, `rfc`, `razonSocial` | Folio `FAC-000001` |
| `consultarPagoPorReferencia` | `referencia` | Folio previo para recuperación |
| `consultarFacturaPorPago` | `folioPago` | Folio de factura previo |

Ejemplo con el cliente Zeep del entorno virtual, después de iniciar el servicio:

```python
from decimal import Decimal
from zeep import Client

cliente = Client("http://localhost:8002/?wsdl")
folio = cliente.service.autorizarPago(
    "RES-1", Decimal("5400.00"), "MXN", "tok_aprobada"
)
print(folio)  # PAG-000001
print(cliente.service.consultarPago(folio))  # APROBADO
factura = cliente.service.emitirFactura(
    folio, "XAXX010101000", "Cliente de prueba"
)
print(factura)  # FAC-000001
print(cliente.service.reembolsarPago(folio))  # True
```

Las monedas admitidas son `MXN`, `USD`, `EUR` y `CAD`. Los únicos tokens de
simulación son `tok_aprobada` (aprueba), `tok_fondos_insuficientes` y
`tok_rechazada` (ambos rechazan con `Client.PagoRechazado`). Un token distinto
produce `Client.TokenInvalido`. El monto debe ser mayor que cero o se devuelve
`Client.MontoInvalido`; una moneda desconocida produce
`Client.MonedaNoSoportada`.

Una referencia solo admite una autorización aprobada: los intentos posteriores
producen `Client.PagoDuplicado`. Un folio inexistente produce
`Client.PagoInexistente`. Reembolsar dos veces produce
`Client.PagoYaReembolsado`. La factura requiere un pago aprobado, RFC válido
(3 o 4 letras, 6 dígitos y 3 caracteres alfanuméricos) y razón social; los
errores respectivos son `Client.PagoNoFacturable`, `Client.RfcInvalido` y
`Client.RazonSocialInvalida`. Una segunda factura produce
`Client.FacturaDuplicada`. Una referencia o razón social vacía también se
rechaza. El servicio no guarda ni imprime tokens ni datos de tarjetas.

El servicio SOAP de Pagos conserva pagos y facturas en `soap/pagos.sqlite3`
(o en la ruta indicada por `HOTEL_PAGOS_DB`). El cliente Java y los endpoints
REST de pago, consulta, cancelación con reembolso y factura están implementados.
La base SQLite no participa en la transacción MySQL; las referencias de reserva
permiten consultar y reconciliar una autorización si falla el guardado en MySQL.
La prueba de integración en vivo con MySQL y ambos servicios SOAP sigue pendiente.
