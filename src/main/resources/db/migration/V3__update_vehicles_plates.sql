UPDATE vehicles
SET license_plate = REPLACE(license_plate, '-', '')
WHERE license_plate LIKE '%-%';
