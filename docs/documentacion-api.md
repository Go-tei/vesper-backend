# VESPER — Documentación de la API REST

La API recibe y devuelve JSON en UTF-8. La especificación del backend ejecutado describe 39 operaciones en 27 rutas. Cada operación tiene una solicitud en la colección Postman. En la tienda la base es `/api`. En ejecución local directa se utiliza `http://localhost:8090/api`. El endpoint de salud y OpenAPI viven fuera de esa base. Los importes se expresan en CLP enteros. Las fechas del servidor se serializan en ISO 8601.

- Swagger UI en `/swagger-ui/index.html`.
- Especificación OpenAPI en `/v3/api-docs`.
- Colección importable en [vesper.postman_collection.json](vesper.postman_collection.json).
- Integración y despliegue en [APIs e Integración](apis-integracion.md) · [Despliegue](despliegue.md).

## Autenticación

Enviar `Authorization: Bearer <accessToken>` para operaciones privadas. En Swagger, usar **Authorize** y pegar el token en el esquema Bearer. El token se obtiene en login o registro. Para POST de autenticación se envía `X-Vesper-CSRF: 1`. La cookie `vesper_refresh` viaja en renovación y cierre de sesión. Las herramientas de API como Postman deben conservar su cookie jar.

El registro público asigna `CUSTOMER`. `ADMIN` se concede desde la gestión autorizada o la inicialización privada. Las respuestas incluyen datos permitidos del usuario. La contraseña y la credencial de renovación se mantienen fuera del JSON.

| Método y ruta | Acceso | Entrada | Respuesta |
| --- | --- | --- | --- |
| POST `/api/auth/register` | Público | `name`, `email`, `password` | 201, sesión y usuario. |
| POST `/api/auth/login` | Público | `email`, `password` | 200, sesión y usuario. |
| POST `/api/auth/refresh` | Cookie | Cookie y cabecera CSRF | 200, sesión renovada. |
| POST `/api/auth/logout` | Cookie | Cookie y cabecera CSRF | 204. |
| GET `/api/auth/me` | Sesión | Bearer | 200, usuario. |
| GET `/api/users/me` | Sesión | Bearer | 200, usuario. |
| PUT `/api/users/me` | Sesión | `name`, `email`, `phone`, `address`; cambio de correo o contraseña requiere `currentPassword` | 200, usuario actualizado. |
| GET `/api/users`, `/api/users/{id}` | ADMIN | ID numérico en detalle | 200, lista o usuario. |
| POST `/api/users` | ADMIN | Datos de cuenta, contraseña, `role`, `active`, dirección opcional | 201, usuario. |
| PUT `/api/users/{id}` | ADMIN | Datos de cuenta, `role`, `active`, contraseña opcional | 200, usuario. |
| DELETE `/api/users/{id}` | ADMIN | ID numérico | 204, desactivación. |

Las contraseñas de creación o cambio requieren al menos 8 caracteres y como máximo 72 bytes UTF-8. El correo es único. La dirección, cuando está presente, contiene `street`, `number`, `apartment`, `commune`, `region` y `postalCode`, además del ID en lectura.

```json
{
  "name": "Cliente Vesper",
  "email": "cliente@example.test",
  "password": "<contraseña de prueba>"
}
```

Una respuesta de acceso incluye el token y el usuario.

```json
{
  "accessToken": "<JWT>",
  "user": {
    "id": 42, "name": "Cliente Vesper", "email": "cliente@example.test",
    "role": "CUSTOMER", "phone": null, "active": true, "address": null
  }
}
```

## Catálogo y contacto

| Método y ruta | Acceso | Entrada | Respuesta |
| --- | --- | --- | --- |
| GET `/api/products` | Público | Consulta opcional `q`, `categoryId` o `category`, `available`, `offers` | 200, lista de productos. |
| GET `/api/products/{id}` | Público | ID numérico | 200, producto. |
| POST `/api/products` | ADMIN | Datos de producto | 201, producto. |
| PUT `/api/products/{id}` | ADMIN | Datos de producto | 200, producto. |
| DELETE `/api/products/{id}` | ADMIN | ID numérico | 204, eliminación lógica. |
| GET `/api/categories`, `/api/categories/{id}` | Público | ID numérico en detalle | 200, lista o categoría. |
| POST `/api/categories` | ADMIN | `name`, `description` opcional | 201, categoría. |
| PUT `/api/categories/{id}` | ADMIN | `name`, `description` opcional | 200, categoría. |
| DELETE `/api/categories/{id}` | ADMIN | ID numérico | 204; 409 si hay productos activos asociados. |
| POST `/api/contact` | Público | `name`, `email`, `subject`, `message` | 201, ID, estado y fecha de creación. |
| GET `/api/admin/contact` | ADMIN | — | 200, mensajes. |
| PATCH `/api/admin/contact/{id}/status` | ADMIN | `status`: `NEW`, `IN_PROGRESS` o `RESOLVED` | 200, mensaje. |

`q` busca en nombre y descripción y admite hasta 120 caracteres. `category` acepta nombre o slug. `available=true` devuelve productos con stock, y `available=false` devuelve agotados. `offers=true` devuelve descuentos vigentes y `offers=false` devuelve productos a precio normal. Los campos de lectura de producto incluyen `id`, `categoryId`, `category`, `name`, `slug`, `description`, `price`, `discount`, `stock`, `imageUrl`, `active` y `effectivePrice`. La categoría incluye `id`, `name`, `slug`, `description` y `active`.

Este JSON crea un producto con descuento.

```json
{
  "categoryId": 1,
  "name": "Polera de demostración",
  "description": "Producto temporal para comprobar CRUD.",
  "price": 19990,
  "discount": 10,
  "stock": 4,
  "imageUrl": "assets/img/inuyasha-tee-real.png"
}
```

## Carrito y pedidos

Los endpoints de carrito corresponden a la cuenta autenticada. El ID usado en una ruta `/items/{productId}` es el ID del producto. Una cantidad válida está entre 1 y 20. El carrito devuelve `items`, `subtotal` y `count`. Cada línea contiene `productId`, `quantity`, `unitPrice`, `subtotal` y `available`.

| Método y ruta | Acceso | Entrada | Respuesta |
| --- | --- | --- | --- |
| GET `/api/cart` | Sesión | — | 200, carrito. |
| POST `/api/cart/items` | Sesión | `productId`, `quantity` | 200, carrito. |
| PUT `/api/cart/items/{productId}` | Sesión | `quantity` | 200, carrito. |
| DELETE `/api/cart/items/{productId}` | Sesión | ID numérico | 200, carrito. |
| DELETE `/api/cart` | Sesión | — | 200, carrito vacío. |
| POST `/api/cart/merge` | Sesión | `items` con `productId` y `quantity` | 200, carrito combinado. |
| POST `/api/orders` | Público o sesión | `Idempotency-Key` UUID, datos del checkout | 201, aprobación; 200, rechazo. |
| GET `/api/orders/me` | Sesión | — | 200, pedidos propios. |
| GET `/api/orders/{id}` | Propietario, ADMIN o invitado con credencial de recibo | UUID. Cookie `vesper_receipt` o `X-Receipt-Token` para invitado | 200, pedido. |
| GET `/api/admin/orders` | ADMIN | — | 200, pedidos aprobados. |
| PATCH `/api/admin/orders/{id}/status` | ADMIN | UUID, `status` | 200, pedido actualizado. |

En compra con sesión se utiliza el carrito del servidor. Para invitado, el JSON incluye `items` con identificadores y cantidades. Una repetición del mismo intento conserva su clave de idempotencia y payload. Tras un rechazo, un nuevo intento utiliza una clave nueva. El despacho requiere `address`, `commune` y `region`. La respuesta contiene `paymentStatus`, `order` y `receiptToken` si corresponde. Un rechazo trae `order: null`, y una compra de invitado aprobada entrega una credencial de recibo opaca. Los campos comerciales como precio, descuento y total se resuelven en el servidor.

```json
{
  "name": "Cliente de prueba",
  "email": "compras@example.test",
  "phone": "+56912345678",
  "deliveryMethod": "PICKUP",
  "paymentOutcome": "APPROVED",
  "items": [{"productId": 1, "quantity": 1}]
}
```

La aprobación responde con la cabecera `Location: /api/orders/{id}`. En compra invitada, el navegador conserva la cookie `vesper_receipt` con `HttpOnly`, `SameSite=Lax`, alcance al único pedido, vigencia de 24 horas y `Secure` en producción. Las herramientas de API pueden usar la cabecera de comprobante de forma explícita. El pedido incluye `id`, `userId`, `createdAt`, `customer`, `items`, `subtotal`, `shippingCost`, `total`, `status` y `paymentStatus`. Las líneas conservan `productId`, `productName`, `unitPrice`, `quantity` y `subtotal`. Los pedidos aprobados pasan de `CONFIRMED` a `PROCESSING`. Según la modalidad pasan por `READY` para retiro o `SHIPPED` para despacho, y finalizan en `DELIVERED`.

## Reportes, salud y errores

| Método y ruta | Acceso | Respuesta |
| --- | --- | --- |
| GET `/api/admin/reports/sales` | ADMIN | 200, `orderCount`, `totalSales`, `unitsSold`, `topProducts`. |
| GET `/api/admin/reports/stock` | ADMIN | 200, `criticalProducts` y agregados en `categories`. |
| GET `/api/admin/dashboard` | ADMIN | 200, `productCount`, `userCount`, `orderCount`, `totalSales`, `recentOrders`, `criticalStockCount`. |
| GET `/actuator/health` | Público | 200, `{"status":"UP"}` con dependencias operativas. |
| GET `/v3/api-docs` | Público | 200, OpenAPI JSON. |

| HTTP | Significado en VESPER |
| --- | --- |
| 200 | Lectura, actualización o simulación de pago rechazada con resultado de negocio explícito. |
| 201 | Registro, creación o compra aprobada. |
| 204 | Cierre de sesión o eliminación lógica sin cuerpo. |
| 400 | Campo inválido, JSON incorrecto o entrada incompleta. |
| 401 | Identidad, credenciales o sesión inválidas. |
| 403 | Rol, propietario o política de origen incompatible con la operación. |
| 404 | Recurso ausente o sin visibilidad. |
| 409 | Conflicto de integridad, idempotencia, disponibilidad o estado. |
| 500 | Error interno con mensaje seguro. |
| 503 | Health o reenvío temporalmente indisponibles. |

En respuesta a un error usar el mensaje seguro, respetar el código HTTP y mostrar junto al campo afectado los detalles de validación disponibles.

Ejemplo de respuesta para un campo inválido.

```json
{
  "status": 400,
  "code": "BAD_REQUEST",
  "message": "Revisa los campos indicados e inténtalo nuevamente.",
  "fieldErrors": {"email": "Escribe un correo válido."}
}
```
