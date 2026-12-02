-- Catálogo de src/data/seed.js en Go-tei/vesper (f25ae0d).
-- Conserva los identificadores y las rutas de las imágenes del frontend.
INSERT INTO categories (id, name, slug) VALUES
    (1, 'Polera', 'polera'),
    (2, 'Polerón', 'poleron'),
    (3, 'Accesorio', 'accesorio');

INSERT INTO products (id, category_id, name, slug, description, price, discount, stock, image_url) VALUES
    (1, 2, 'Polerón The Sopranos Noir', 'poleron-the-sopranos-noir',
        'Hoodie negro oversize con gráfica estilo noir inspirada en The Sopranos.', 42990, 0, 12, 'assets/img/sopranos-hoodie-real.png'),
    (2, 1, 'Polera Twin Peaks Red Room', 'polera-twin-peaks-red-room',
        'Polera gráfica inspirada en Twin Peaks con referencia a la Red Room.', 26990, 20, 12, 'assets/img/twinpeaks-tee-real.png'),
    (3, 3, 'Gorro Blade Runner Neon', 'gorro-blade-runner-neon',
        'Gorra negra con bordado futurista y estética cyber-noir inspirada en Blade Runner.', 18990, 0, 12, 'assets/img/bladerunner-cap-real.png'),
    (4, 1, 'Polera Björk Avant Pop', 'polera-bjork-avant-pop',
        'Diseño art-pop de alto contraste inspirado en el imaginario visual de Björk.', 27990, 20, 12, 'assets/img/bjork-tee-real.png'),
    (5, 2, 'Polerón Pearl Monochrome', 'poleron-pearl-monochrome',
        'Polerón con vibra cinematográfica y gráfica oscura inspirado en Pearl.', 41990, 0, 12, 'assets/img/pearl-hoodie-real.png'),
    (6, 1, 'Polera Psycho Shower Scene', 'polera-psycho-shower-scene',
        'Polera monocromática con gráfica thriller inspirada en Psycho.', 25990, 0, 12, 'assets/img/psycho-tee-real.png'),
    (7, 3, 'Gorro Sade Smooth Operator', 'gorro-sade-smooth-operator',
        'Gorro de perfil elegante con inspiración visual en Sade.', 17990, 0, 12, 'assets/img/sade-cap-real.png'),
    (8, 2, 'Polerón Bowie Lightning', 'poleron-bowie-lightning',
        'Hoodie glam con rayo icónico y energía inspirada en David Bowie.', 43990, 0, 12, 'assets/img/bowie-hoodie-real.png'),
    (9, 1, 'Polera PlayStation 2 Boot Sequence', 'polera-playstation-2-boot-sequence',
        'Gráfica retro-gamer inspirada en la identidad visual de PlayStation 2.', 24990, 20, 12, 'assets/img/ps2-tee-real.png'),
    (10, 3, 'Gorro PlayStation 1 Retro Core', 'gorro-playstation-1-retro-core',
        'Accesorio con look retro y detalles inspirados en la primera PlayStation.', 16990, 0, 12, 'assets/img/ps1-cap-real.png'),
    (11, 2, 'Polerón Evangelion Test Type-01', 'poleron-evangelion-test-type-01',
        'Polerón técnico de alto contraste inspirado en Evangelion y Unit-01.', 44990, 0, 12, 'assets/img/eva-hoodie-real.png'),
    (12, 1, 'Polera Inuyasha Moonlight', 'polera-inuyasha-moonlight',
        'Polera anime con paleta rojo/negro inspirada en Inuyasha.', 26990, 0, 12, 'assets/img/inuyasha-tee-real.png'),
    (13, 1, 'Polera Parasyte Mutation', 'polera-parasyte-mutation',
        'Diseño oscuro de sci-fi corporal inspirado en Parasyte.', 27990, 0, 3, 'assets/img/parasyte-tee-real.png');

SELECT setval(pg_get_serial_sequence('categories', 'id'), (SELECT max(id) FROM categories));
SELECT setval(pg_get_serial_sequence('products', 'id'), (SELECT max(id) FROM products));
