# VESPER — Modelo relacional y diccionario de datos

El esquema privado `vesper` guarda identidad, catálogo, compra y contacto. Las migraciones Flyway del backend reproducen la estructura y los datos iniciales. La normalización separa roles, categorías, líneas de carrito y líneas de pedido. Los importes, la identidad de contacto y las direcciones de pedido conservan su valor histórico por requisito comercial.

![Diagrama de relaciones de PostgreSQL. Las relaciones opcionales de invitado se explican en el texto.](diagrama-er.svg)

En las relaciones con asterisco el pedido y el pago admiten usuarios invitados. Todo pedido aprobado tiene un pago aprobado; un intento rechazado no necesita pedido. Los mensajes de contacto admiten remitentes sin cuenta.

## Diccionario de datos

**PK** señala la clave primaria y **FK** una referencia. **UQ** señala unicidad. Los identificadores numéricos son `bigint` de identidad. Los instantes de auditoría usan `timestamptz`.

| Tabla | Columnas y tipos | Integridad y significado |
| --- | --- | --- |
| `roles` | `id` PK, `name varchar(20)` | Rol único `ADMIN` o `CUSTOMER`. |
| `users` | `id` PK, `role_id` FK, `name varchar(120)`, `email varchar(254)`, `password_hash varchar(100)`, `phone varchar(30)`, `active boolean`, `created_at`, `updated_at` | Correo UQ en minúscula, contraseña BCrypt, estado activo por defecto, teléfono opcional. |
| `addresses` | `id` PK, `user_id` FK UQ, `street varchar(180)`, `number varchar(20)`, `apartment varchar(30)`, `commune varchar(100)`, `region varchar(100)`, `postal_code varchar(20)` | Una dirección por perfil. Calle, comuna y región son obligatorias. |
| `refresh_tokens` | `id` PK, `user_id` FK, `token_hash varchar(64)` UQ, `family_id uuid`, `expires_at`, `revoked_at`, `created_at` | Credencial de renovación resumida mediante hash, agrupada por sesión, con expiración y revocación. |
| `categories` | `id` PK, `name varchar(60)`, `slug varchar(100)` UQ, `description varchar(500)`, `active boolean`, `created_at`, `updated_at` | Nombre visible único sin distinguir mayúsculas entre categorías activas. |
| `products` | `id` PK, `category_id` FK, `name varchar(120)`, `slug varchar(160)` UQ, `description varchar(1000)`, `price numeric(8,0)`, `discount integer`, `stock integer`, `image_url varchar(1000)`, `active boolean`, `created_at`, `updated_at` | Precio CLP de 1 a 10.000.000, descuento de 0 a 90%, stock de 0 a 100.000 y retiro lógico. |
| `carts` | `id` PK, `user_id` FK UQ, `created_at`, `updated_at` | Un carrito persistente por usuario. |
| `cart_items` | `id` PK, `cart_id` FK, `product_id` FK, `quantity integer` | Una línea por producto en cada carrito y entre 1 y 20 unidades. |
| `orders` | `id uuid` PK, `user_id` FK opcional, `receipt_token_hash varchar(64)`, `customer_name varchar(100)`, `customer_email varchar(150)`, `customer_phone varchar(20)`, `delivery_method varchar(12)`, `delivery_address varchar(200)`, `delivery_commune varchar(200)`, `delivery_region varchar(200)`, `subtotal`, `shipping_cost`, `total` como `numeric(14,0)`, `status varchar(16)`, `payment_status varchar(12)`, `created_at` | Guarda venta aprobada. Retiro tiene costo cero; despacho exige destino y cuesta 3.990. Total corresponde a subtotal más envío. El hash de recibo existe para compra de invitado. |
| `order_items` | `id` PK, `order_id` FK, `product_id` FK, `product_name varchar(120)`, `unit_price numeric(14,0)`, `quantity integer`, `subtotal numeric(14,0)` | Una línea por producto de la compra. Conserva nombre y precio confirmado. Subtotal igual a precio por cantidad. |
| `payments` | `id` PK, `order_id` FK UQ opcional, `amount numeric(14,0)`, `status varchar(12)`, `payment_method varchar(20)`, `created_at`, `idempotency_key uuid` UQ, `request_hash varchar(64)`, `user_id` FK opcional | Pago simulado de monto positivo. Aprobación asociada a pedido y rechazo sin pedido. Clave idempotente y huella del intento. |
| `contact_messages` | `id` PK, `name varchar(100)`, `email varchar(254)`, `subject varchar(100)`, `message varchar(2000)`, `status varchar(20)`, `created_at` | Estado `NEW`, `IN_PROGRESS` o `RESOLVED`. |

Las claves foráneas evitan registros huérfanos. El inventario usa el índice parcial por stock crítico y las consultas históricas usan índices por usuario y fecha. Hay índices sobre categorías de productos, referencias de líneas y familias y expiración de credenciales. El contacto usa un índice combinado de estado y fecha. Los registros de catálogo y usuario se retiran lógicamente para mantener historial.

## Inicialización reproducible

1. Crea una instancia PostgreSQL dedicada para VESPER y configura las variables JDBC. Para operación remota utiliza el procedimiento de roles y TLS. [Despliegue](despliegue.md)
2. Inicia el backend. Flyway aplica `V1__relational_schema.sql` para esquema y roles académicos, y `V2__import_vesper_catalog.sql` para las tres categorías y los trece productos del catálogo.
3. Hibernate valida el esquema. Confirma `GET /actuator/health`, y comprueba el catálogo sin autenticación mediante `GET /api/categories` y `GET /api/products`.
4. La cuenta administradora inicial se configura desde variables privadas cuando la base aún no tiene un administrador. La semilla de catálogo conserva imágenes y precios y excluye cuentas del frontend anterior.

Usa estas consultas de lectura en la base asignada a VESPER.

```sql
SELECT version, description, success
FROM vesper.flyway_schema_history
ORDER BY installed_rank;

SELECT COUNT(*) AS categories FROM vesper.categories;
SELECT COUNT(*) AS products FROM vesper.products;
```
