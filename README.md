# API Billetera Digital

[![CI](https://github.com/codeuserbelike/api-billetera-digital/actions/workflows/ci.yml/badge.svg)](https://github.com/codeuserbelike/api-billetera-digital/actions/workflows/ci.yml)

API REST para la gestión de una billetera digital desarrollada con **Java 21** y **Spring Boot**. Permite el registro e inicio de sesión con **JWT**, creación de cuentas de ahorro, depósitos, retiros, transferencias atómicas entre cuentas y consulta de historial paginado con filtros por fecha.

## Características Principales

- **Autenticación y Autorización Stateless:** Registro y login con contraseñas cifradas en **BCrypt** y tokens **JWT (HS256)**. Roles `USER` y `ADMIN`.
- **Aislamiento de Cuentas:** Cada usuario autenticado solo puede operar y consultar sus propias cuentas.
- **Operaciones Financieras Seguras:**
  - Precisión monetaria con `BigDecimal` (`NUMERIC(19, 2)` en base de datos).
  - Validación de saldo suficiente y restricción de saldos negativos tanto en lógica de negocio como en base de datos (`CHECK (balance >= 0)`).
  - Transferencias atómicas con `@Transactional` y bloqueo pesimista (`PESSIMISTIC_WRITE`) en orden determinístico para prevenir condiciones de carrera y *deadlocks*.
- **Historial Paginado:** Consulta de movimientos por cuenta con paginación (`page`, `size`, `sort`) y filtro opcional por rango de fechas (`from`, `to`).
- **Migraciones Versionadas:** Esquema gestionado con **Flyway** (`V1__init_schema.sql`), compatible con PostgreSQL y H2.
- **Manejo Global de Errores:** Respuestas JSON consistentes mediante `@RestControllerAdvice`.
- **Documentación Interactiva:** OpenAPI 3 / Swagger UI con soporte para autenticación Bearer JWT.

## Arquitectura

```mermaid
flowchart LR
    Client["Cliente HTTP / Swagger UI"] --> Security["SecurityFilterChain + JwtAuthenticationFilter"]
    Security --> Controller["Controllers (@RestController)"]
    Controller --> Service["Services (@Service / @Transactional)"]
    Service --> Repo["Repositories (Spring Data JPA)"]
    Repo --> DB["PostgreSQL (Prod/Docker) / H2 (Dev/Test)"]
```

## Stack Tecnológico

| Categoría | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot (Web MVC, Data JPA, Security, Validation) |
| Base de Datos | PostgreSQL 16 (Docker/Prod), H2 (perfil `dev` y pruebas) |
| Migraciones | Flyway |
| Seguridad | Spring Security + JJWT (0.12.6) + BCrypt |
| Documentación API | springdoc-openapi (Swagger UI) |
| Pruebas | JUnit 5, Mockito, SpringBootTest, MockMvc |
| DevOps | Docker (multi-stage), Docker Compose, GitHub Actions |

## Endpoints Principales

| Método | Ruta | Descripción | Acceso |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Registrar nuevo usuario | Público |
| `POST` | `/api/v1/auth/login` | Iniciar sesión y obtener JWT | Público |
| `POST` | `/api/v1/accounts` | Crear cuenta de ahorros | Autenticado (`USER`/`ADMIN`) |
| `GET` | `/api/v1/accounts` | Listar mis cuentas | Autenticado |
| `GET` | `/api/v1/accounts/{accountNumber}` | Consultar detalle de cuenta | Dueño o `ADMIN` |
| `POST` | `/api/v1/transactions/deposit` | Realizar depósito | Dueño |
| `POST` | `/api/v1/transactions/withdraw` | Realizar retiro | Dueño |
| `POST` | `/api/v1/transactions/transfer` | Transferir entre cuentas | Dueño de cuenta origen |
| `GET` | `/api/v1/transactions/account/{accountNumber}` | Historial paginado (`from`, `to`) | Dueño o `ADMIN` |
| `GET` | `/api/v1/admin/accounts` | Listar todas las cuentas | `ADMIN` |
| `PATCH` | `/api/v1/admin/accounts/{accountNumber}/status` | Activar o congelar cuenta | `ADMIN` |

## Cómo Ejecutar

### Opción 1: Modo desarrollo local con H2 (sin Docker)

Requiere **JDK 21** instalado y configurado en `JAVA_HOME`.

En Windows (PowerShell):
```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

En Linux/macOS:
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Consola H2: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:billetera_dev`, usuario `sa`, sin contraseña)

### Opción 2: Con Docker Compose (API + PostgreSQL)

```bash
docker compose up --build
```

La API quedará disponible en `http://localhost:8080` conectada a PostgreSQL 16.

## Ejemplos de Uso (`curl`)

```bash
# 1. Registrar usuario
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"fullName":"Orlando Mo","email":"orlando@example.com","password":"Password123!"}'

# 2. Guardar el token JWT devuelto
TOKEN="<TU_JWT_AQUI>"

# 3. Crear cuenta de ahorros en COP
curl -X POST http://localhost:8080/api/v1/accounts \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"currency":"COP"}'

# 4. Depositar dinero
curl -X POST http://localhost:8080/api/v1/transactions/deposit \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"accountNumber":"4012345678","amount":500000.00,"description":"Consignación inicial"}'

# 5. Transferir a otra cuenta
curl -X POST http://localhost:8080/api/v1/transactions/transfer \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"sourceAccountNumber":"4012345678","targetAccountNumber":"4087654321","amount":120000.00,"description":"Pago"}'

# 6. Consultar historial paginado
curl "http://localhost:8080/api/v1/transactions/account/4012345678?page=0&size=10" \
  -H "Authorization: Bearer $TOKEN"
```

## Pruebas

Para ejecutar las pruebas unitarias (JUnit 5 + Mockito) y de integración (`@SpringBootTest` + `MockMvc`):

```powershell
.\mvnw.cmd verify
```

## Estructura del Proyecto

```text
api-billetera-digital/
├── .github/workflows/ci.yml
├── docs/DEPLOY_AWS.md
├── Dockerfile
├── docker-compose.yml
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/orlandomo/wallet/
    │   │   ├── config/          # OpenAPI / Swagger
    │   │   ├── controller/      # Controladores REST
    │   │   ├── domain/          # Entidades JPA y enums
    │   │   ├── dto/             # Records de entrada/salida y validaciones
    │   │   ├── exception/       # Excepciones de negocio y @RestControllerAdvice
    │   │   ├── repository/      # Interfaces Spring Data JPA
    │   │   ├── security/        # JWT, UserDetailsService y SecurityFilterChain
    │   │   └── service/         # Lógica de negocio y mappers
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       └── db/migration/V1__init_schema.sql
    └── test/
        ├── java/com/orlandomo/wallet/
        │   ├── controller/WalletIntegrationTest.java
        │   └── service/TransactionServiceTest.java
        └── resources/application-test.yml
```

## Próximos Pasos

- Implementar llaves de idempotencia (`Idempotency-Key`) para evitar cargos duplicados en reintentos de red.
- Agregar `spring-boot-starter-actuator` y métricas para observabilidad en producción.
- Configurar despliegue continuo hacia AWS ECS/RDS (ver [docs/DEPLOY_AWS.md](docs/DEPLOY_AWS.md)).

