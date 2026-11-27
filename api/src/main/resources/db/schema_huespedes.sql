CREATE TABLE IF NOT EXISTS huesped (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(120) NOT NULL,
    correo VARCHAR(254) NOT NULL,
    telefono VARCHAR(30) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_huesped_correo UNIQUE (correo)
);
