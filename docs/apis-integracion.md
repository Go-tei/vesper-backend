# VESPER — APIs e Integración

## Arquitectura

```text
Chrome, Firefox, Safari
  │ React + HashRouter + Context, Fetch JSON
  ▼
Cloudflare Pages
  │ Pages Function /api/*, mismo origen y Set-Cookie
  ▼
Render · contenedor Java 21
  │ Spring Security → Controller → Service → JPA Repository
  │ JDBC PostgreSQL + TLS
  ▼
Supabase PostgreSQL · esquema privado · Flyway
```

En desarrollo, Vite reenvía `/api` a Spring Boot. La API también se puede inspeccionar directamente mediante Swagger o Postman. En este flujo, Vite y la Function de Pages reenvían solicitudes. Spring Boot ejecuta reglas de negocio y emite respuestas autorizadas. El navegador no requiere claves de Supabase.

## Intercambio HTTP y CRUD

1. Un componente monta la vista, consume el estado compartido y solicita la información que necesita.
2. El servicio Fetch construye la URL, serializa el JSON y agrega Bearer para operaciones autenticadas.
3. Spring Security valida firma, expiración e identidad. El controlador recibe parámetros y valida el DTO.
4. El servicio inicia la transacción correspondiente y comprueba invariantes. Los repositorios JPA delegan la persistencia a Hibernate y JDBC.
5. La respuesta DTO actualiza estado y DOM. La vista muestra carga, éxito, lista vacía o error según el resultado.

| Operación | Ejemplo | Efecto |
| --- | --- | --- |
| Crear | POST `/api/products` | Inserta un producto con categoría válida. |
| Leer | GET `/api/products/1` | Devuelve el estado persistido del producto. |
| Actualizar | PUT `/api/products/1` | Actualiza los campos permitidos. |
| Eliminar | DELETE `/api/products/1` | Retira lógicamente el producto y preserva referencias históricas. |

Para el contrato, consultar [Documentación de la API](documentacion-api.md).

## Conexión JDBC y esquema

La conexión suministra URL, usuario y contraseña por variables privadas. Flyway aplica migraciones versionadas y Hibernate valida la estructura. La base usa tipos `NUMERIC` para importes y restricciones SQL para proteger relaciones y cantidades. La importación de catálogo conserva nombres, categorías, imágenes y precios de la semilla original.

En Supabase, la URL JDBC puede utilizar Session Pooler sobre el puerto 5432. El esquema de VESPER queda fuera de las API de datos públicas y usa permisos separados de migración y ejecución cuando se configuran ambas cuentas. Los permisos de negocio pertenecen al servidor Spring. Consulte [Despliegue](despliegue.md).

## Sesión, renovación, orígenes y autorización

- **Inicio.** Spring valida correo y BCrypt. La respuesta entrega JWT de acceso. La credencial de renovación queda en cookie HttpOnly, con `Secure` en producción, `SameSite=Lax` y alcance a las rutas de autenticación.
- **Peticiones privadas.** React conserva el access token en memoria y lo envía como Bearer. Spring comprueba rol, cuenta activa y pertenencia cuando se accede a recursos privados.
- **Recarga y expiración.** React invoca refresh. El navegador adjunta la cookie automáticamente al origen correspondiente. El servidor rota la credencial, invalida la anterior y emite un access token nuevo. Los reintentos del cliente reutilizan la renovación en curso.
- **Cierre.** El backend revoca la sesión de renovación y solicita borrar su cookie. React retira identidad y token de su estado para responder a la navegación privada.
- **Origen.** Operaciones de cookie usan una cabecera CSRF específica y verificación de orígenes. CORS permite únicamente los orígenes configurados. En Cloudflare Pages la Function permite operar con cookie propia, aunque la API se ejecute en el dominio Render. Esta arquitectura reduce dependencias de cookies de terceros y su verificación en iPhone se registra por separado.

## Compra

1. El navegador envía datos de cliente, modalidad, resultado de simulación y clave idempotente. Para compra invitada envía también cantidades e identificadores.
2. El servidor identifica el carrito de cuenta cuando corresponde, valida entradas, obtiene precios y toma bloqueos de productos en un orden consistente.
3. Calcula descuentos, subtotal y envío en CLP. Busca una operación con la misma clave antes de aplicar cambios.
4. Si la simulación se aprueba, persiste el pedido, la instantánea de las líneas y el pago, descuenta stock y limpia el carrito correspondiente en la transacción.
5. En rechazo registra el intento de pago y conserva carrito e inventario. El usuario puede intentar de nuevo.
6. El comprobante aprobado se consulta con Bearer del propietario, permiso administrativo o credencial opaca de invitado. El servidor emite una cookie HttpOnly de vigencia breve, limitada a la ruta del pedido. El reporteo incluye ventas aprobadas.

Una edición posterior del catálogo no cambia los valores históricos del comprobante.

## Fallos y comprobación

Los errores de entrada e integridad se traducen a estados HTTP consistentes. React preserva formularios y carrito cuando corresponde, y presenta el mensaje sin sustituir la API por la semilla. Un pedido aprobado que se reintenta con la misma clave conserva su identidad, protegiendo contra el doble clic y la pérdida de la respuesta.

La evidencia de ejecución se registra con fecha, entorno y resultados en [Cobertura y testing](cobertura-testing.md). El servicio local con PostgreSQL comprueba la integración de capas. La prueba de servicios remotos requiere las instancias de Supabase, Render y Cloudflare, además de una verificación desde sus respectivas URLs.
