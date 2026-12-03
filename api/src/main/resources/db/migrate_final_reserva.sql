-- Ejecutar manualmente una vez sobre hotel_colibri, después de respaldar la base.
-- No borra reservas ni modifica sus valores actuales.
ALTER TABLE reserva DROP CHECK chk_reserva_estado;
ALTER TABLE reserva ADD CONSTRAINT chk_reserva_estado
  CHECK (estado IN ('PENDIENTE','CONFIRMADA','EN_CURSO','FINALIZADA','CANCELADA'));
ALTER TABLE reserva ADD COLUMN referencia_pago VARCHAR(100) NULL;
ALTER TABLE reserva ADD CONSTRAINT uk_reserva_referencia_pago UNIQUE (referencia_pago);
ALTER TABLE reserva ADD CONSTRAINT uk_reserva_folio_pago UNIQUE (folio_pago);
ALTER TABLE reserva ADD CONSTRAINT uk_reserva_folio_factura UNIQUE (folio_factura);
