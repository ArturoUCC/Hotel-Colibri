CREATE TABLE IF NOT EXISTS habitacion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    numero VARCHAR(10) NOT NULL,
    tipo VARCHAR(20) NOT NULL,
    capacidad INT NOT NULL,
    precio_noche DECIMAL(12,2) NOT NULL,
    activa BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_habitacion_numero UNIQUE (numero),
    CONSTRAINT chk_habitacion_tipo CHECK (tipo IN ('SENCILLA', 'DOBLE', 'SUITE')),
    CONSTRAINT chk_habitacion_capacidad CHECK (capacidad > 0),
    CONSTRAINT chk_habitacion_precio CHECK (precio_noche > 0)
);
