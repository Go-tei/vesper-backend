# VESPER API

Backend de VESPER, tienda streetwear del proyecto DSY1104 de Duoc UC. Spring Boot 3.5 y Java 21 sirven la API REST consumida por el [frontend React](https://github.com/Go-tei/vesper). PostgreSQL guarda catálogo, cuentas, carritos, pedidos y mensajes.

## Arranque local

Requiere Java 21, Docker con Compose o PostgreSQL accesible, y una terminal. El wrapper descarga Maven en el primer uso.

```bash
export SPRING_DATASOURCE_PASSWORD="$(openssl rand -hex 24)"
export JWT_SECRET="$(openssl rand -base64 48)"
docker compose up -d db
./mvnw spring-boot:run
```

Por defecto PostgreSQL escucha en `127.0.0.1:5432` y la API en `8090`. Flyway crea el esquema privado `vesper`, las tablas y el catálogo. Hibernate valida el modelo. Abre `http://localhost:8090/actuator/health` y `http://localhost:8090/swagger-ui/index.html`. Para iniciar la primera cuenta administradora, agrega `ADMIN_EMAIL` y `ADMIN_PASSWORD` a la sesión antes de ejecutar Spring. Usa tu propio correo y una contraseña de al menos 12 caracteres. Con la cuenta creada, retira esas dos variables y reinicia.

En PowerShell, establece las variables mediante `$env:NOMBRE = 'valor'` y usa `.\mvnw.cmd spring-boot:run`. Si cargas un archivo `.env`, recuerda que Docker Compose lo lee y Spring Boot toma los valores del entorno del proceso. Mantén en ambos la misma contraseña de PostgreSQL.

En la carpeta del frontend, ejecuta `npm ci` y `npm run dev`. Vite usa `http://127.0.0.1:8090` como destino de su proxy local.

## Pruebas

```bash
./mvnw test
./mvnw clean package
```

Para las pruebas que conectan PostgreSQL, crea una base independiente y establece `VESPER_TEST_DB_URL`, `VESPER_TEST_DB_USER` y `VESPER_TEST_DB_PASSWORD`. CI configura PostgreSQL 17 temporal. Los informes están en `target/surefire-reports/` y `target/site/jacoco/`. En Windows el equivalente de cada comando usa `.\mvnw.cmd`.

## API y despliegue

- El contrato OpenAPI se sirve en `/v3/api-docs` y se puede explorar en `/swagger-ui/index.html`.
- `src/main/resources/db/migration/` contiene las migraciones. `scripts/` contiene la preparación de roles y permisos de Supabase.
- `Dockerfile` construye y arranca el JAR como usuario no privilegiado. `render.yaml` declara el servicio y su comprobación de salud.
- El ZIP académico contiene también la [guía de despliegue](docs/despliegue.md), con TLS, Flyway, Render y Cloudflare. Usa las instrucciones del frontend para el proxy que conserva la sesión en el mismo origen.

## Cotizaciones de Starken

El checkout usa el servicio SOAP público de Starken para consultar localidades y cotizar un bulto embalado según origen, destino, peso (kg) y medidas (cm). La cotización es informativa y queda fuera del monto del pedido simulado. La API de VESPER solo consulta tarifas y disponibilidad, sin emitir una orden de flete.

Para mostrar sucursales dentro de VESPER, configura `STARKEN_AGENCY_AUTHORIZATION` con el valor de `Authorization` asignado por Starken para su API de agencias. `STARKEN_AGENCY_URL` permite usar la URL HTTPS que corresponda al ambiente habilitado. El valor predeterminado apunta al endpoint de QA documentado en la guía de Emisión H2H. Si el listado no está habilitado, el checkout enlaza al mapa público de Starken.
