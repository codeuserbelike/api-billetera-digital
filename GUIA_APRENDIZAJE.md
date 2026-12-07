# Guía de Aprendizaje — `api-billetera-digital`

Esta guía está pensada para ti, **Orlando**, para que conectes lo que ya dominas en **Python / FastAPI** con **Java 21 / Spring Boot** y puedas explicar cada decisión técnica del proyecto con seguridad en una entrevista.

---

## 1. Mapa Rápido: FastAPI (Python) ↔ Spring Boot (Java)

| Concepto en FastAPI | Equivalente en este proyecto (Spring Boot) | Dónde verlo |
|---|---|---|
| `APIRouter` + `@router.post(...)` | `@RestController` + `@RequestMapping` + `@PostMapping` | `controller/*.java` |
| `Pydantic BaseModel` + validadores | Java `record` + anotaciones `@NotBlank`, `@DecimalMin`, `@Valid` | `dto/*.java` |
| `Depends(...)` (inyección de dependencias) | Inyección por constructor (Spring inyecta beans `@Service`, `@Repository`) | `service/*.java`, `controller/*.java` |
| Patrón Repository (clases CRUD en Mongo/SQL) | Interfaces que extienden `JpaRepository<T, ID>` (Spring genera la implementación) | `repository/*.java` |
| `HTTPException` + `@app.exception_handler` | Excepciones propias + `@RestControllerAdvice` (`@ExceptionHandler`) | `exception/*.java` |
| `python-jose` + `passlib` (bcrypt) + `OAuth2PasswordBearer` | `jjwt` (`JwtService`) + `BCryptPasswordEncoder` + `JwtAuthenticationFilter` | `security/*.java` |
| `alembic` (migraciones) | **Flyway** (`V1__init_schema.sql`) | `resources/db/migration/` |
| `pytest` + `TestClient` | **JUnit 5** + **Mockito** + `MockMvc` | `src/test/java/...` |

---

## 2. Recorrido Archivo por Archivo

### Configuración y Migraciones
- `pom.xml`: Equivalente a `pyproject.toml` / `requirements.txt`. Define Java 21, Spring Boot, JPA, Security, Flyway, PostgreSQL, H2, `jjwt` y `springdoc-openapi`.
- `application.yml`: Configuración base (conexión a PostgreSQL por variables de entorno, `ddl-auto: validate` para que Hibernate solo valide que las tablas coincidan con las entidades y no las modifique solo).
- `application-dev.yml` y `application-test.yml`: Perfiles para usar **H2 en memoria** (con `MODE=PostgreSQL`) y así desarrollar o correr pruebas sin necesitar Docker levantado.
- `V1__init_schema.sql`: Crea las tablas `users`, `accounts` y `transactions` con llaves foráneas, índices y `CHECK` constraints (`balance >= 0`, `amount > 0`).

### Capa `domain/` (Entidades JPA)
- `User`, `Account`, `Transaction`: Clases anotadas con `@Entity` que representan tablas en SQL.
- `Role` (`USER`, `ADMIN`), `AccountStatus` (`ACTIVE`, `FROZEN`), `TransactionType` (`DEPOSIT`, `WITHDRAWAL`, `TRANSFER`): Enums guardados como texto (`@Enumerated(EnumType.STRING)`).
- **Dato clave:** Para dinero se usa `BigDecimal` (`NUMERIC(19, 2)`), nunca `double` ni `float`, porque los flotantes tienen errores de redondeo binario.

### Capa `repository/` (Acceso a Datos)
- `UserRepository`, `AccountRepository`, `TransactionRepository`: Solo defines la interfaz y Spring Data JPA genera las consultas SQL en tiempo de ejecución.
- En `AccountRepository`, `findByAccountNumberForUpdate` usa `@Lock(LockModeType.PESSIMISTIC_WRITE)` que se traduce en SQL a `SELECT ... FOR UPDATE`.
- En `TransactionRepository`, `findAccountHistory` recibe un `Pageable` y devuelve `Page<Transaction>`, resolviendo paginación y ordenamiento automáticamente.

### Capa `dto/` y `exception/`
- Todos los DTOs son `record` de Java 21 (inmutables, concisos, sin boilerplate de getters/setters).
- `GlobalExceptionHandler` (`@RestControllerAdvice`) intercepta excepciones de negocio (`BusinessRuleException`, `ForbiddenOperationException`, `ResourceNotFoundException`, `ConflictException`) y errores de validación (`MethodArgumentNotValidException`), devolviendo siempre el mismo formato JSON (`ErrorResponse`).

### Capa `security/` (JWT + Cadena de Filtros)
1. `SecurityConfig`: Configura la `SecurityFilterChain`. Desactiva CSRF (porque es una API stateless con JWT, no usa cookies de sesión), exige `SessionCreationPolicy.STATELESS`, permite rutas públicas (`/api/v1/auth/**`, Swagger, H2 console), exige rol `ADMIN` en `/api/v1/admin/**` y registra `JwtAuthenticationFilter` antes del filtro estándar de usuario/contraseña.
2. `JwtService`: Firma y valida tokens HMAC-SHA256 con la librería `jjwt`.
3. `CustomUserDetailsService`: Busca el usuario por email en PostgreSQL/H2 y convierte su `Role` en `ROLE_USER` o `ROLE_ADMIN`.
4. `JwtAuthenticationFilter`: Extiende `OncePerRequestFilter`. Lee el header `Authorization: Bearer <token>`, valida el JWT y carga el usuario en el `SecurityContextHolder` para que los controladores reciban `Authentication authentication`.

### Capa `service/` y `controller/`
- `AuthService` / `AuthController`: Registro (cifra contraseña con BCrypt y evita correos duplicados con `409 Conflict`) y login (delega en `AuthenticationManager`).
- `AccountService` / `AccountController`: Crea cuentas con número único de 10 dígitos (`40...`), lista cuentas del usuario y valida propiedad.
- `TransactionService` / `TransactionController`: Implementa depósito, retiro, transferencia atómica e historial paginado.
- `AdminController`: Permite a un `ADMIN` listar todas las cuentas y cambiar su estado (`ACTIVE`/`FROZEN`).

---

## 3. Conceptos Clave para Entrevista

### ¿Cómo funciona `@Transactional` en una transferencia?
En `TransactionService.transfer(...)`, `@Transactional` envuelve toda la operación (debitar cuenta origen, acreditar cuenta destino y guardar el registro en `transactions`) dentro de **una sola transacción de base de datos**. Si ocurre cualquier excepción en medio (por ejemplo, saldo insuficiente o error de base de datos), Spring hace **rollback automático** y ninguno de los dos saldos cambia.

### ¿Por qué usar bloqueo pesimista (`PESSIMISTIC_WRITE`) y orden determinístico?
Si dos peticiones concurrentes intentan retirar o transferir desde la misma cuenta al mismo tiempo, ambas podrían leer el saldo anterior antes de restar (*race condition*). Con `SELECT ... FOR UPDATE`, la segunda transacción espera a que la primera termine.
Además, al bloquear dos cuentas en una transferencia, siempre bloqueamos primero el número de cuenta menor alfabéticamente (`source.compareTo(target) < 0`). Esto evita **deadlocks** si A transfiere a B al mismo instante que B transfiere a A.

---

## 4. Preguntas Probables en Entrevista (y Cómo Responderlas)

1. **¿Por qué usaste `BigDecimal` en lugar de `double` para los saldos?**
   > Porque `double` y `float` usan aritmética binaria de punto flotante (IEEE 754) y no pueden representar exactamente decimales como `0.1`, causando errores de redondeo en cálculos financieros. `BigDecimal` con `NUMERIC(19, 2)` garantiza exactitud decimal.

2. **¿Cómo garantizas que una transferencia no deje una cuenta a la mitad si falla algo?**
   > El método `transfer` está anotado con `@Transactional`. Todo ocurre en una única transacción ACID: si falla cualquier validación o escritura, Spring revierte todos los cambios (*rollback*).

3. **¿Cómo evitas condiciones de carrera si dos transferencias ocurren al mismo tiempo sobre la misma cuenta?**
   > Uso bloqueo pesimista (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) en `AccountRepository.findByAccountNumberForUpdate`, y bloqueo las cuentas origen y destino en orden determinístico por número de cuenta para prevenir *deadlocks*.

4. **¿Qué diferencia hay entre `401 Unauthorized` y `403 Forbidden` en tu API?**
   > `401` ocurre cuando falta el token JWT o es inválido (el usuario no está autenticado; lo maneja `HttpStatusEntryPoint`). `403` ocurre cuando sí está autenticado, pero intenta operar sobre la cuenta de otro usuario (`ForbiddenOperationException`) o acceder a `/api/v1/admin/**` sin rol `ADMIN`.

5. **¿Por qué usas DTOs (`record`) en vez de devolver directamente las entidades `@Entity` en los controladores?**
   > Para desacoplar el contrato de la API del modelo de base de datos, evitar exponer campos sensibles como `passwordHash`, evitar problemas de serialización con relaciones `LAZY` de JPA y aplicar validaciones de entrada (`@Valid`) limpiamente.

6. **¿Por qué tienes `ddl-auto: validate` y Flyway en lugar de `ddl-auto: update`?**
   > En producción, `update` es riesgoso porque Hibernate puede alterar tablas sin control. Con Flyway (`V1__init_schema.sql`), cada cambio de esquema está versionado en SQL, es reproducible en cualquier entorno y `validate` verifica al arrancar que las entidades coincidan con la base de datos.

7. **¿Por qué desactivaste CSRF en Spring Security?**
   > Porque esta es una API REST *stateless* autenticada mediante header `Authorization: Bearer <JWT>`, no mediante cookies de sesión del navegador, por lo que no es vulnerable a ataques CSRF basados en cookies automáticas.

8. **¿Cómo manejas errores de validación y excepciones de negocio?**
   > Centralizo el manejo en `GlobalExceptionHandler` con `@RestControllerAdvice`. Así, errores de DTO (`MethodArgumentNotValidException`), reglas de negocio (`BusinessRuleException` → 400), conflictos (`ConflictException` → 409) o recursos no encontrados (`ResourceNotFoundException` → 404) devuelven un JSON uniforme (`ErrorResponse`).

9. **¿Qué diferencia hay entre tus pruebas unitarias y tus pruebas de integración?**
   > En `TransactionServiceTest` uso JUnit 5 + Mockito para aislar `TransactionService` con repositorios simulados y probar rápidamente reglas de negocio (saldo insuficiente, misma cuenta, otra moneda, permisos). En `WalletIntegrationTest` uso `@SpringBootTest` + `MockMvc` con H2 real y Flyway para verificar todo el flujo HTTP end-to-end: seguridad JWT, serialización, persistencia y códigos de estado.
