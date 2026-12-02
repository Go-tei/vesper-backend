# Ejecución y despliegue de VESPER

VESPER usa React y Vite en Cloudflare Pages, Java 21 y Spring Boot en Render, y PostgreSQL en Supabase. Cloudflare Pages Functions reenvía las rutas `/api/*` a Render. El navegador recibe la cookie de sesión en el origen de la tienda. Cada operación comercial llega a Spring Boot.

## Ejecución para la defensa

1. Abre el proyecto backend. Requiere Java 21 y Docker Compose, o una instancia PostgreSQL 17 disponible.
2. Configura las variables en la terminal y arranca el backend.

   ```bash
   export SPRING_DATASOURCE_PASSWORD="$(openssl rand -hex 24)"
   export JWT_SECRET="$(openssl rand -base64 48)"
   docker compose up -d db
   ./mvnw spring-boot:run
   ```

   Para conservar el volumen de la base entre ejecuciones, usa la misma contraseña de PostgreSQL. Guarda las variables en un archivo privado fuera del repositorio o en tu administrador de secretos. Spring Boot las toma del entorno de la terminal. Docker Compose también puede leer el archivo `.env`.

3. Para crear el primer administrador, define `ADMIN_EMAIL` y `ADMIN_PASSWORD` antes del arranque. Usa un correo propio y una contraseña larga. Una vez que la cuenta exista, retira ambas variables y reinicia la API.
4. Comprueba `http://localhost:8090/actuator/health` y abre `http://localhost:8090/swagger-ui/index.html`. La primera ejecución aplica las migraciones del esquema y del catálogo.
5. En la carpeta frontend, usa Node.js 22.12 o superior y ejecuta:

   ```bash
   npm ci
   npm run dev
   ```

6. Abre `http://localhost:5173`. Si cambias el puerto de Vite, agrega su origen exacto a `CORS_ALLOWED_ORIGINS`. Si cambias el de Spring, define `VESPER_DEV_API_TARGET` en el frontend.

En Windows usa PowerShell, variables `$env:JWT_SECRET = '…'` y los comandos `.\mvnw.cmd spring-boot:run`, `.\mvnw.cmd test` y `.\mvnw.cmd clean package`. Si instalaste PostgreSQL por separado, crea la base `vesper`, configura un usuario local y las variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`. La demostración local usa esa base aislada y el proxy de Vite.

## 1. Supabase PostgreSQL

1. Crea un proyecto dedicado en Supabase. En **Connect**, elige **Session pooler** y anota el host, la referencia del proyecto, la base y el puerto `5432`. Descarga el certificado CA del proyecto en **Database → Settings → SSL Configuration**.
2. Abre **SQL Editor** como administrador de la base y ejecuta una vez `scripts/supabase-roles.sql` del backend. Crea el esquema privado `vesper`, el propietario `vesper_migrator` y el usuario de ejecución `vesper_app`.
3. Conecta mediante `psql` con la cuenta administrativa y configura contraseñas independientes cuando te las solicite:

   ```text
   \password vesper_migrator
   \password vesper_app
   ```

   Para la sesión de `psql`, usa el host y el usuario del panel **Connect** junto con `sslmode=verify-full` y `sslrootcert=/ruta/al/certificado`. Evita pegar contraseñas en el editor SQL, el historial de la terminal o Git.

4. En la terminal del backend, configura temporalmente:

   | Variable | Valor |
   | --- | --- |
   | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://HOST_DEL_POOLER:5432/postgres?sslmode=verify-full&sslrootcert=/ruta/al/certificado` |
   | `SPRING_DATASOURCE_USERNAME` | `vesper_migrator.REFERENCIA_DEL_PROYECTO` |
   | `SPRING_DATASOURCE_PASSWORD` | Contraseña privada del migrador |

   Ejecuta `./mvnw flyway:migrate` y `./mvnw flyway:validate` con Java 21. En Windows usa `.\mvnw.cmd`. Con `psql` conectado como migrador, ejecuta `scripts/supabase-runtime-grants.sql` mediante `\i` o con la opción `-f`. Repite la validación y los permisos al aplicar futuras migraciones.
5. En **Settings → Data API**, deshabilita la API de datos si el proyecto está dedicado a VESPER. Si la organización la necesita para otros esquemas, conserva `vesper` fuera de **Exposed schemas**. Los roles `anon` y `authenticated` carecen de acceso a sus tablas. La identidad de los usuarios de la tienda se valida en Spring Security.
6. Verifica con una conexión separada como `vesper_app.REFERENCIA_DEL_PROYECTO` que `SELECT count(*) FROM vesper.products;` entrega 13 tras una inicialización limpia. Usa ese usuario y su contraseña en Render.

Referencia para el pooler, TLS y Data API.
[Conexiones PostgreSQL](https://supabase.com/docs/guides/database/connecting-to-postgres) · [Configuración de Data API](https://supabase.com/docs/guides/api/securing-your-api)

## 2. Render

1. Publica el proyecto backend en un repositorio público separado y conecta ese repositorio en **Render → New → Blueprint** con `render.yaml`. También puedes crear un **Web Service** con runtime **Docker**, plan **Free**, Dockerfile de la raíz y comprobación de salud `/actuator/health`.
2. En **Environment → Secret Files**, agrega el certificado CA del proyecto como `supabase-ca.crt`. Render lo monta en `/etc/secrets/supabase-ca.crt`.
3. Configura estas variables. Usa la URL que entrega Render únicamente después de crear el servicio.

   | Variable | Valor |
   | --- | --- |
   | `SPRING_PROFILES_ACTIVE` | `prod` |
   | `SPRING_DATASOURCE_URL` | `jdbc:postgresql://HOST_DEL_POOLER:5432/postgres?sslmode=verify-full&sslrootcert=/etc/secrets/supabase-ca.crt` |
   | `SPRING_DATASOURCE_USERNAME` | `vesper_app.REFERENCIA_DEL_PROYECTO` |
   | `SPRING_DATASOURCE_PASSWORD` | Contraseña privada de ejecución |
   | `SPRING_FLYWAY_ENABLED` | `false` tras ejecutar Flyway con el migrador |
   | `JWT_SECRET` | Salida privada de `openssl rand -base64 48` |
   | `RECEIPT_SECRET` | Otra clave aleatoria estable para comprobantes de invitados |
   | `CORS_ALLOWED_ORIGINS` | Origen HTTPS exacto de Cloudflare Pages y, para usar Swagger, origen HTTPS de Render, separados por comas |
   | `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Variables temporales para crear la primera cuenta administradora |
   | `PORT` | Variable que entrega Render a la aplicación |

4. Una vez aplicado el esquema, realiza el primer despliegue y revisa **Logs** y `/actuator/health`. Consulta `/api/products` y verifica la apertura de `/swagger-ui/index.html`. Después de validar la cuenta inicial, retira las variables de administrador. Conserva las claves JWT y de comprobantes en el gestor de secretos de Render.
5. El plan gratuito puede suspender el proceso tras 15 minutos sin tráfico. Antes de la defensa verifica el estado `UP` en `/actuator/health` y carga el catálogo.

[Servicios gratuitos de Render](https://render.com/docs/free) · [Blueprints](https://render.com/docs/blueprint-spec)

## 3. Cloudflare Pages

1. En **Workers & Pages**, crea un proyecto **Pages** mediante **Connect to Git** y elige `Go-tei/vesper`. Para validar la integración antes de publicar, usa un despliegue de vista previa de la rama de desarrollo y autoriza su origen concreto en Render. La rama de producción será `main` una vez aprobada la integración.
2. Configura **Framework preset** como Vite si se ofrece, **Build command** `npm run build`, **Build output directory** `dist` y **Root directory** en la raíz. Agrega `NODE_VERSION=22` a la configuración de compilación.
3. En **Settings → Variables and Secrets**, agrega `API_ORIGIN` en los entornos requeridos con el origen HTTPS exacto del servicio de Render, sin `/api` ni otra ruta. Deja `VITE_API_URL` sin definir para usar `/api`. Pages genera la función en `functions/api/[[path]].js`.
4. En Render configura `CORS_ALLOWED_ORIGINS` con el origen exacto de Pages, más los orígenes verificados que usarás. Revisa la aplicación desde esa URL. La cookie `HttpOnly` y `Secure` viaja en el mismo origen de la tienda al iniciar sesión y al recargar.
5. Desde dos navegadores, inicia sesión con perfiles de demostración autorizados. Crea un producto de prueba, confirma su aparición en el segundo navegador y realiza una compra simulada. Comprueba stock, historial, recarga de sesión y restricciones por rol. Repite el flujo de recarga en Safari de iPhone.

Cloudflare publica el directorio `dist` y compila la función desde el repositorio. En GitHub Pages, el build mantiene rutas hash y assets relativos. GitHub Pages por sí solo sirve archivos estáticos, así que requiere un proxy de API y una política de dominios compatibles para mantener la sesión. El workflow de GitHub Pages se activa al definir la variable de repositorio `VITE_API_URL` con la API compatible. Usa Cloudflare Pages para la entrega integral.

[Cloudflare Pages con Git](https://developers.cloudflare.com/pages/configuration/git-integration/) · [Variables de Pages Functions](https://developers.cloudflare.com/pages/functions/bindings/)

## Configuración pública y secretos

`VITE_API_URL` se incorpora al JavaScript público al compilar. `API_ORIGIN` es un valor de ejecución de Pages Functions. Las contraseñas PostgreSQL y las claves de firma se configuran únicamente en el backend. Usa el perfil `prod` para exigir la cookie segura. Mantén los orígenes sin barra final y sin comodines.
