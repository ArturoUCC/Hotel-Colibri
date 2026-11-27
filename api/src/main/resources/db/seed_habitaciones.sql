INSERT INTO habitacion (numero, tipo, capacidad, precio_noche, activa)
VALUES
    ('101', 'SENCILLA', 1, 1200.00, TRUE),
    ('102', 'DOBLE', 2, 1800.00, TRUE),
    ('201', 'SUITE', 4, 3500.00, TRUE)
ON DUPLICATE KEY UPDATE numero = numero;
