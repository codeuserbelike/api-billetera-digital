# Guía de Despliegue en AWS (Arquitectura de Referencia)

> **Nota:** Este documento es una guía arquitectónica de referencia. No hay infraestructura aprovisionada ni desplegada en AWS actualmente.

## Arquitectura Propuesta

Para llevar `api-billetera-digital` a producción en AWS de forma segura y escalable, se recomienda la siguiente arquitectura:

```mermaid
flowchart LR
    Client["Cliente / App Móvil"] --> ALB["Application Load Balancer (HTTPS)"]
    ALB --> ECS["ECS Fargate (Contenedor Docker Spring Boot)"]
    ECS --> RDS["Amazon RDS for PostgreSQL (Multi-AZ)"]
    ECS --> SM["AWS Secrets Manager (JWT_SECRET, DB_PASSWORD)"]
    GHA["GitHub Actions (CI/CD)"] --> ECR["Amazon ECR (Imagen Docker)"]
    ECR --> ECS
```

## Componentes Principales

1. **Amazon ECR (Elastic Container Registry):** Almacena la imagen Docker generada a partir del `Dockerfile` multi-stage del proyecto.
2. **Amazon ECS con Fargate:** Ejecuta el contenedor de la API sin administrar servidores EC2. Permite escalar tareas automáticamente según CPU/memoria.
3. **Application Load Balancer (ALB):** Expone la API por HTTPS (con certificado TLS en AWS Certificate Manager) y balancea el tráfico hacia las tareas de ECS.
4. **Amazon RDS for PostgreSQL:** Base de datos administrada en una subred privada. Al iniciar la aplicación, Flyway (`V1__init_schema.sql`) aplica automáticamente las migraciones.
5. **AWS Secrets Manager:** Inyecta `DB_URL`, `DB_USER`, `DB_PASSWORD` y `JWT_SECRET` como variables de entorno seguras en la definición de tarea de ECS, evitando credenciales en el código.
6. **Amazon CloudWatch:** Centraliza los logs de la aplicación y métricas básicas de los contenedores.

## Alternativa Simplificada: AWS Elastic Beanstalk

Para un entorno de pruebas o portafolio con menor configuración de red:
- Empaquetar el `.jar` con `./mvnw package` o usar el `Dockerfile` directamente en Elastic Beanstalk (plataforma Docker).
- Conectar a una instancia RDS PostgreSQL mediante las variables de entorno `DB_URL`, `DB_USER`, `DB_PASSWORD` y `JWT_SECRET`.

## Flujo CI/CD Sugerido (GitHub Actions)

1. En cada `push` a `main`, ejecutar `./mvnw verify` (ya configurado en `.github/workflows/ci.yml`).
2. Si las pruebas pasan, construir la imagen Docker, etiquetarla con el SHA del commit y subirla a Amazon ECR.
3. Actualizar el servicio de ECS Fargate para desplegar la nueva revisión sin tiempo de inactividad (*rolling update*).
