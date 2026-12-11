\set ON_ERROR_STOP on
\if :{?replace}
\else
  \echo 'This deletes all clients, vehicles, service orders and stock movements and resets product stock.'
  \echo 'Run it again with -v replace=yes'
  \quit
\endif

BEGIN;

SELECT setseed(0.42);

TRUNCATE stock_movements, service_order_items, service_orders, vehicles, clients RESTART IDENTITY;

CREATE FUNCTION pg_temp.rnd(low INT, high INT) RETURNS INT LANGUAGE sql VOLATILE AS $$
    SELECT low + floor(random() * (high - low + 1))::INT
$$;

CREATE FUNCTION pg_temp.move(p_product BIGINT, p_type TEXT, p_quantity INT, p_time TIMESTAMP,
                             p_reason TEXT, p_user BIGINT, p_order BIGINT) RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    previous INT;
    following INT;
BEGIN
    SELECT stock_quantity INTO previous FROM products WHERE id = p_product;
    following := CASE p_type
        WHEN 'IN' THEN previous + p_quantity
        WHEN 'OUT' THEN previous - p_quantity
        ELSE p_quantity
    END;
    UPDATE products SET stock_quantity = following WHERE id = p_product;
    INSERT INTO stock_movements (product_id, type, quantity, previous_quantity, new_quantity, reason,
                                 service_order_id, user_id, created_at)
    VALUES (p_product, p_type, p_quantity, previous, following, p_reason, p_order, p_user, p_time);
END $$;

CREATE TEMP TABLE sim_job (service TEXT, price NUMERIC(10, 2), pattern TEXT) ON COMMIT DROP;
INSERT INTO sim_job VALUES
    ('Troca de óleo', 40, 'Óleo Motor%'),
    ('Troca de óleo', 40, 'Óleo Motor%'),
    ('Troca de filtro de óleo', 25, 'Filtro de Óleo%'),
    ('Revisão geral', 180, 'Óleo Motor%'),
    ('Troca de pastilhas', 80, 'Pastilha%'),
    ('Troca de fluido de freio', 60, 'Fluido de Freio%'),
    ('Troca de kit relação', 120, 'Kit Relação%'),
    ('Instalação de corrente', 70, 'Corrente%'),
    ('Troca de bateria', 30, 'Bateria%'),
    ('Troca de vela', 35, 'Vela%'),
    ('Troca de filtro de ar', 30, 'Filtro de Ar%'),
    ('Troca de pneu', 50, 'Pneu%'),
    ('Regulagem de válvulas', 220, NULL),
    ('Diagnóstico elétrico', 90, NULL);

CREATE TEMP TABLE sim_vehicle (id BIGINT, client_id BIGINT, joined INT, mileage INT, last_day INT) ON COMMIT DROP;
CREATE TEMP TABLE sim_arrival (product_id BIGINT PRIMARY KEY, day INT) ON COMMIT DROP;

DO $$
DECLARE
    days CONSTANT INT := 730;
    total_clients CONSTANT INT := 180;
    total_vehicles CONSTANT INT := 240;
    first_names TEXT[] := ARRAY['Ana','Bruno','Camila','Diego','Eduarda','Felipe','Gabriela','Henrique','Isabela',
        'Jorge','Larissa','Marcelo','Natália','Otávio','Paula','Rafael','Sabrina','Thiago','Vanessa','William'];
    last_names TEXT[] := ARRAY['Silva','Santos','Oliveira','Costa','Ferreira','Ribeiro','Carvalho','Araújo','Melo'];
    cities TEXT[] := ARRAY['São Paulo','Osasco','Guarulhos','Campinas','Santo André','Barueri'];
    brands TEXT[] := ARRAY['Honda','Honda','Honda','Honda','Honda','Yamaha','Yamaha','Yamaha','Suzuki','Kawasaki'];
    models TEXT[] := ARRAY['CG 160','Biz 125','NXR 160 Bros','CB 300F','PCX 160','Factor 150','Fazer 250',
        'XTZ 150','Yes 125','Ninja 400'];
    colors TEXT[] := ARRAY['Preta','Vermelha','Azul','Prata','Branca','Cinza'];
    start_day TIMESTAMP := date_trunc('day', localtimestamp) - INTERVAL '730 days';
    users_ids BIGINT[];
    joined_day INT;
    owner_index INT;
    model_index INT;
    new_id BIGINT;
    vehicle sim_vehicle%ROWTYPE;
    product products%ROWTYPE;
    job sim_job%ROWTYPE;
    d INT;
    n INT;
    volume INT;
    age INT;
    operator_id BIGINT;
    opened TIMESTAMP;
    finished TIMESTAMP;
    morning TIMESTAMP;
    order_id BIGINT;
    order_status TEXT;
    entry INT;
    used BIGINT[];
    used_product BIGINT;
    first_service TEXT;
    jobs_count INT;
    services NUMERIC(10, 2);
    parts NUMERIC(10, 2);
    discount NUMERIC(10, 2);
BEGIN
    SELECT array_agg(id ORDER BY id) INTO users_ids FROM users WHERE active;
    IF users_ids IS NULL THEN
        RAISE EXCEPTION 'No active user found. Start the API once so the admin user is created.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM products WHERE active) THEN
        RAISE EXCEPTION 'No active product found. Run the Flyway migrations first.';
    END IF;

    FOR i IN 0 .. total_clients - 1 LOOP
        joined_day := CASE WHEN i < total_clients * 0.3 THEN 0
            ELSE floor((i - total_clients * 0.3) / (total_clients * 0.7) * (days - 20))::INT END;
        INSERT INTO clients (name, document_number, phone, email, city, state, active, created_at)
        VALUES (
            first_names[1 + i % array_length(first_names, 1)] || ' ' || last_names[1 + i % array_length(last_names, 1)],
            '000.' || lpad((i + 1)::TEXT, 3, '0') || '.000-00',
            '(11) 9' || pg_temp.rnd(1000, 9999) || '-' || pg_temp.rnd(1000, 9999),
            'cliente' || (i + 1) || '@example.com',
            cities[pg_temp.rnd(1, array_length(cities, 1))],
            'SP',
            random() > 0.04,
            start_day + joined_day * INTERVAL '1 day' + INTERVAL '9 hours');
    END LOOP;

    FOR i IN 1 .. total_vehicles LOOP
        owner_index := CASE WHEN i <= total_clients THEN i - 1 ELSE pg_temp.rnd(0, total_clients - 1) END;
        joined_day := CASE WHEN owner_index < total_clients * 0.3 THEN 0
            ELSE floor((owner_index - total_clients * 0.3) / (total_clients * 0.7) * (days - 20))::INT END;
        model_index := pg_temp.rnd(1, array_length(models, 1));
        entry := pg_temp.rnd(500, 30000);
        INSERT INTO vehicles (client_id, license_plate, brand, model, year, color, current_mileage, created_at)
        VALUES (
            owner_index + 1,
            'S' || chr(65 + (i / 26) % 26) || chr(65 + i % 26) || (i % 10) || chr(65 + (i * 7) % 26)
                || lpad((i % 100)::TEXT, 2, '0'),
            brands[model_index],
            models[model_index],
            pg_temp.rnd(2016, 2024)::TEXT,
            colors[pg_temp.rnd(1, array_length(colors, 1))],
            entry,
            start_day + joined_day * INTERVAL '1 day' + INTERVAL '9 hours')
        RETURNING id INTO new_id;
        INSERT INTO sim_vehicle VALUES (new_id, owner_index + 1, joined_day, entry, joined_day);
    END LOOP;

    UPDATE products SET stock_quantity = 0, created_at = start_day WHERE active;
    FOR product IN SELECT * FROM products WHERE active ORDER BY id LOOP
        PERFORM pg_temp.move(product.id, 'IN', greatest(coalesce(product.minimum_stock, 0), 3) * 3,
            start_day + INTERVAL '7 hours', 'Estoque inicial', users_ids[1], NULL);
    END LOOP;

    FOR d IN 0 .. days LOOP
        morning := least(start_day + d * INTERVAL '1 day' + INTERVAL '7 hours', localtimestamp);

        FOR product IN SELECT p.* FROM products p JOIN sim_arrival a ON a.product_id = p.id
                       WHERE a.day = d ORDER BY p.id LOOP
            PERFORM pg_temp.move(product.id, 'IN', greatest(coalesce(product.minimum_stock, 0), 3) * 3,
                morning, 'Compra de fornecedor', users_ids[1], NULL);
            DELETE FROM sim_arrival a WHERE a.product_id = product.id;
        END LOOP;

        IF d % 30 = 15 THEN
            SELECT * INTO product FROM products WHERE active ORDER BY random() LIMIT 1;
            IF product.stock_quantity > 0 THEN
                PERFORM pg_temp.move(product.id, 'ADJUSTMENT', product.stock_quantity - 1,
                    morning, 'Inventário', users_ids[1], NULL);
            END IF;
        END IF;

        CONTINUE WHEN extract(DOW FROM start_day + d * INTERVAL '1 day') = 0;

        volume := 1 + round(d::NUMERIC / days * 2)::INT + pg_temp.rnd(0, 1);

        FOR n IN 0 .. volume - 1 LOOP
            SELECT * INTO vehicle FROM sim_vehicle v WHERE v.joined <= d ORDER BY random() LIMIT 1;
            operator_id := users_ids[pg_temp.rnd(1, array_length(users_ids, 1))];
            opened := least(start_day + d * INTERVAL '1 day' + (8 + n * 9.0 / volume) * INTERVAL '1 hour',
                localtimestamp);
            finished := least(opened + pg_temp.rnd(1, 30) * INTERVAL '1 hour', localtimestamp);
            age := days - d;

            order_status := CASE WHEN random() < 0.06 THEN 'CANCELLED' ELSE 'COMPLETED' END;
            IF age <= 7 AND random() < (CASE WHEN age <= 1 THEN 0.9 ELSE 0.35 END) THEN
                order_status := (ARRAY['OPEN','IN_PROGRESS','IN_PROGRESS','WAITING_PARTS'])[pg_temp.rnd(1, 4)];
            END IF;

            entry := vehicle.mileage + (d - vehicle.last_day) * pg_temp.rnd(15, 45);
            UPDATE sim_vehicle v SET mileage = entry, last_day = d WHERE v.id = vehicle.id;

            INSERT INTO service_orders (client_id, vehicle_id, user_id, status, entry_mileage, created_at, completed_at)
            VALUES (vehicle.client_id, vehicle.id, operator_id, order_status, entry, opened,
                CASE WHEN order_status = 'COMPLETED' THEN finished END)
            RETURNING id INTO order_id;

            used := ARRAY[]::BIGINT[];
            first_service := NULL;
            jobs_count := CASE WHEN random() < 0.25 THEN 2 ELSE 1 END;

            FOR j IN 1 .. jobs_count LOOP
                SELECT * INTO job FROM sim_job ORDER BY random() LIMIT 1;
                CONTINUE WHEN job.service = first_service;
                first_service := job.service;

                INSERT INTO service_order_items (service_order_id, type, description, quantity, unit_price,
                                                 total_price, created_at)
                VALUES (order_id, 'SERVICE', job.service, 1, job.price, job.price, opened);

                SELECT * INTO product FROM products
                WHERE active AND name ILIKE job.pattern ORDER BY random() LIMIT 1;
                CONTINUE WHEN NOT FOUND;

                IF product.stock_quantity < 1 THEN
                    PERFORM pg_temp.move(product.id, 'IN', greatest(coalesce(product.minimum_stock, 0), 3) * 3,
                        opened, 'Compra emergencial', users_ids[1], NULL);
                END IF;
                PERFORM pg_temp.move(product.id, 'OUT', 1, opened,
                    'Saída automática - OS #' || order_id, operator_id, order_id);
                used := used || product.id;

                INSERT INTO service_order_items (service_order_id, type, product_id, description, quantity,
                                                 unit_price, total_price, created_at)
                VALUES (order_id, 'PART', product.id, product.name, 1, product.sale_price, product.sale_price, opened);

                INSERT INTO sim_arrival
                SELECT p.id, d + pg_temp.rnd(3, 12) FROM products p
                WHERE p.id = product.id AND p.stock_quantity <= coalesce(p.minimum_stock, 0)
                ON CONFLICT DO NOTHING;
            END LOOP;

            IF order_status = 'CANCELLED' THEN
                FOREACH used_product IN ARRAY used LOOP
                    PERFORM pg_temp.move(used_product, 'IN', 1, opened,
                        'Estorno - OS #' || order_id || ' cancelada', operator_id, order_id);
                END LOOP;
            END IF;

            SELECT coalesce(sum(total_price) FILTER (WHERE type = 'SERVICE'), 0),
                   coalesce(sum(total_price) FILTER (WHERE type = 'PART'), 0)
            INTO services, parts
            FROM service_order_items WHERE service_order_id = order_id;
            discount := CASE WHEN random() < 0.08 THEN round((services + parts) * 0.05) ELSE 0 END;

            UPDATE service_orders
            SET services_amount = services, parts_amount = parts, discount_amount = discount,
                total_amount = services + parts - discount
            WHERE id = order_id;

            IF order_status = 'COMPLETED' THEN
                UPDATE vehicles SET current_mileage = entry WHERE id = vehicle.id;
            END IF;
        END LOOP;
    END LOOP;
END $$;

COMMIT;

SELECT (SELECT count(*) FROM clients) AS clients,
       (SELECT count(*) FROM vehicles) AS vehicles,
       (SELECT count(*) FROM service_orders) AS service_orders,
       (SELECT count(*) FROM service_order_items) AS items,
       (SELECT count(*) FROM stock_movements) AS stock_movements;
