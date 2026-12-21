# Franchise Management API

API REST para gestionar franquicias, sucursales y productos. Implementada con Java 21, Spring Boot, JPA, Flyway y arquitectura hexagonal ligera. El entorno local usa H2; MySQL se utiliza con Docker Compose o AWS RDS. La aplicación se desplegó en Amazon ECS Fargate con una imagen almacenada en Amazon ECR y persistencia en RDS MySQL privado. El entorno cloud completo, incluida la base de datos, fue aprovisionado mediante Terraform.

## Acceso al despliegue de demostración

La API se ejecuta en AWS (Ohio, `us-east-2`), sin depender de que el equipo local esté encendido. IP pública informada al momento de documentar el despliegue (21 de diciembre de 2026): `13.184.61.15`.

| Recurso | URL pública |
|---|---|
| Swagger UI | [Abrir Swagger](http://13.184.61.15:8080/swagger-ui/index.html) |
| OpenAPI JSON | [Consultar OpenAPI](http://13.184.61.15:8080/v3/api-docs) |
| Health | [Consultar estado de la API](http://13.184.61.15:8080/actuator/health) |
| API REST (URL base) | `http://13.184.61.15:8080/api/v1` |

La IP es dinámica y puede cambiar si ECS sustituye la tarea. Si los enlaces dejan de responder por un redespliegue, consultar la IP vigente siguiendo [despliegue AWS](#despliegue-aws). Este despliegue de práctica expone HTTP sin autenticación; utilizar únicamente datos de prueba.

## Requisitos

- JDK 21 (verificar con `java -version`).
- Git; IntelliJ IDEA opcional.
- No se necesita instalar Maven si se utiliza Maven Wrapper (la primera ejecución descarga dependencias).
- Docker y Docker Compose únicamente para el perfil MySQL.
- Terraform, AWS CLI y una cuenta AWS únicamente para aprovisionar la nube.

## Ejecución local (Windows)

Desde la raíz del repositorio en PowerShell:

```powershell
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

En Linux/macOS o Git Bash:

```bash
./mvnw clean verify
./mvnw spring-boot:run
```

La aplicación utilizará H2 en memoria automáticamente, y Flyway creará el esquema al iniciar. Los datos se pierden al detener el proceso. También se puede importar el `pom.xml` como proyecto Maven en IntelliJ, seleccionar JDK 21 y ejecutar `FranchiseApplication`.

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs
- Health: http://localhost:8080/actuator/health

## Modelo de datos

```mermaid
erDiagram
    FRANCHISE ||--o{ BRANCH : contains
    BRANCH ||--o{ PRODUCT : offers
    FRANCHISE {
      bigint id PK
      varchar name
      bigint version
    }
    BRANCH {
      bigint id PK
      varchar name
      bigint franchise_id FK
      bigint version
    }
    PRODUCT {
      bigint id PK
      varchar name
      int stock
      bigint branch_id FK
      bigint version
    }
```

## Arquitectura

```mermaid
flowchart LR
  REST[REST controllers and request DTOs] --> APP[InventoryService]
  APP --> DOM[Domain records and repository port]
  APP --> PORT[InventoryRepository]
  ADAPTER[JpaInventoryAdapter] -. implements .-> PORT
  ADAPTER --> JPA[Spring Data JPA]
  JPA --> DB[(H2 / MySQL)]
```

- **domain**: registros de negocio inmutables, validaciones y puerto de persistencia; sin dependencias de Spring o JPA.
- **application**: casos de uso, límites transaccionales, validación de pertenencia y existencia.
- **infrastructure**: adaptadores HTTP y JPA, migraciones, manejo de errores y OpenAPI.

Los modelos de dominio también son respuestas JSON, una decisión de simplicidad de este ejercicio; los modelos JPA nunca se exponen. En una API con contratos externos de larga vida, usaría DTOs de respuesta específicos. Las anotaciones de transacción se mantienen en aplicación por pragmatismo; el dominio permanece independiente del framework.

## Endpoints

La versión `1.2` fue publicada en ECR y desplegada en ECS Fargate con la revisión `franchise-iac:2`. Incluye los tres listados complementarios y mantiene los nueve endpoints originales.

Base: `/api/v1`. Cuerpo JSON y códigos HTTP:

| Método | Ruta | Cuerpo | Éxito |
|---|---|---|---|
| GET | /franchises | — | 200 |
| POST | /franchises | {"name":"Cadena"} | 201 |
| GET | /franchises/{id}/branches | — | 200 |
| POST | /franchises/{id}/branches | {"name":"Armenia"} | 201 |
| GET | /branches/{id}/products | — | 200 |
| POST | /branches/{id}/products | {"name":"Portátil","stock":50} | 201 |
| DELETE | /branches/{id}/products/{productId} | — | 204 |
| PATCH | /products/{id}/stock | {"stock":100} | 200 |
| GET | /franchises/{id}/max-stock | — | 200 |
| PATCH | /franchises/{id}/name | {"name":"Nueva cadena"} | 200 |
| PATCH | /branches/{id}/name | {"name":"Pereira"} | 200 |
| PATCH | /products/{id}/name | {"name":"Nuevo producto"} | 200 |

### Listados complementarios

Los tres GET de listados complementan los requisitos del reto y facilitan la exploración del inventario. Las respuestas son arrays JSON en orden ascendente por ID. Por ejemplo, `GET /api/v1/branches/1/products`:

```json
[{"id":2,"branchId":1,"name":"Monitor","stock":80}]
```

Los listados de sucursales y productos filtran por su recurso padre. Si el padre existe y no tiene hijos, devuelven HTTP 200 con `[]`; si no existe, HTTP 404. Los IDs no positivos devuelven HTTP 400. El listado global de franquicias devuelve `[]` si no hay registros. Se usan transacciones de solo lectura y consultas derivadas de Spring Data JPA. No se incorporan paginación ni filtros adicionales por el tamaño acotado del ejercicio.

### Consulta de mayor stock

`GET /api/v1/franchises/1/max-stock`:

```json
[
  {"branchId":1,"branchName":"Armenia","productId":2,"productName":"Monitor","stock":80},
  {"branchId":2,"branchName":"Pereira","productId":3,"productName":"Teclado","stock":100}
]
```

Se devuelve un producto por sucursal que tenga productos, ordenado por ID de sucursal. En empate se elige el menor ID de producto para obtener una respuesta determinista. Las sucursales vacías se omiten; si la franquicia no tiene productos la lista es vacía. Si la franquicia no existe, se responde 404.

La proyección JPQL y `NOT EXISTS` evitan materializar entidades y hacer consultas por sucursal. Un índice compuesto (branch_id, stock, id) facilita las búsquedas correlacionadas, aunque el plan exacto depende de la distribución de datos y del motor. En MySQL 8 también es posible expresar la consulta con ROW_NUMBER().

### Reglas de negocio y errores

- Nombres de 1 a 120 caracteres, no vacíos; se permite repetir nombres porque el enunciado no define unicidad.
- Stock entero, no negativo y obligatorio al crear un producto. PATCH reemplaza la cantidad absoluta, no suma ni resta.
- No se permite eliminar un producto desde una sucursal diferente.
- 400: datos inválidos; 404: recurso inexistente o ajeno; 409: conflicto de persistencia o actualización concurrente.
- Formato de error `application/problem+json` con ProblemDetail. Ejemplo:

```json
{"type":"about:blank","title":"Bad Request","status":400,"detail":"Request validation failed","errors":{"stock":"must be greater than or equal to 0"}}
```

Se usa `@Transactional` para consistencia y `@Version` en entidades para detectar escrituras concurrentes que parten de la misma versión en transacciones solapadas. Una actualización posterior, con una nueva transacción, reemplaza el stock por diseño. No se implementa un contador de ventas, ETag, autenticación ni autorización porque no forman parte del alcance; serían necesarios para una API real.

## Prueba rápida

En IntelliJ, abrir `docs/requests.http` y ejecutar las solicitudes en orden. También se puede probar desde Swagger (copiar los IDs de las respuestas al crear recursos). Con Bash, curl y Python 3:

```bash
bash scripts/smoke.sh
```

### Postman

Importar la [colección Postman](docs/Franchise_Management_API.postman_collection.json) y configurar su variable `baseUrl`:

- Local: `http://localhost:8080/api/v1`.
- AWS: `http://13.184.61.15:8080/api/v1`.

Ejecutar la colección en orden con Run collection. Los scripts de Postman guardan los identificadores generados para las solicitudes posteriores. La colección contiene 16 solicitudes: creación de franquicia, sucursal y productos, consulta de mayor stock, modificación de stock, renombrados, validación negativa, eliminación, consultas de comprobación y los tres listados adicionales. La solicitud con stock negativo debe recibir HTTP 400.

## Pruebas automatizadas

```powershell
.\mvnw.cmd clean verify
```

- **InventoryServiceTest**: JUnit 5 y Mockito; reglas de dominio y casos de uso sin base de datos.
- **InventoryApiTest**: Spring Boot, MockMvc, Flyway y H2; pruebas de solicitudes HTTP simuladas mediante MockMvc, integración con JPA, los doce endpoints y escenarios de error.
- El workflow de GitHub Actions ejecuta Maven, levanta la aplicación con MySQL en Compose, realiza un smoke test y valida Terraform.

## Docker + MySQL

Copiar el archivo de variables (solo desarrollo local):

```powershell
Copy-Item .env.example .env
docker compose up -d --build
docker compose ps
docker compose logs -f api
```

En Bash, usar `cp .env.example .env` en lugar de Copy-Item. Reutilizar Swagger. MySQL no publica su puerto y conserva datos en un volumen. Flyway crea tablas automáticamente; el contenedor usa el perfil prod con conexión MySQL.

Para detener sin eliminar datos: `docker compose down`. Para borrar también la base **local**: `docker compose down -v` (operación destructiva).

Para usar solamente H2 dentro del contenedor:

```bash
docker build -t franchise-api:local .
docker run --rm -p 127.0.0.1:8080:8080 franchise-api:local
```

## Despliegue AWS

### Arquitectura implementada

```mermaid
flowchart LR
    CLIENT[Cliente / Swagger / Postman] -->|HTTP 8080| ECS[ECS Fargate - subred pública]
    ECR[ECR privado] -->|Imagen Docker por digest| ECS
    SM[AWS Secrets Manager] -->|Credenciales administradas por RDS| ECS
    ECS -->|JDBC cifrado - 3306| RDS[(RDS MySQL - subredes privadas)]
    ECS --> LOG[CloudWatch Logs]
    TF[Terraform] -.-> ECR
    TF -.-> ECS
    TF -.-> RDS
```

| Componente | Entorno de demostración |
|---|---|
| Región | Ohio, `us-east-2` |
| VPC | Independiente, dos subredes públicas y dos privadas para RDS |
| ECR | Repositorio privado `franchise-api`, imagen `1.2` (Linux AMD64) referenciada por digest |
| ECS Fargate | Clúster `franchise-iac`, servicio `franchise-iac-service`, revisión `franchise-iac:2`, 0.5 vCPU, 1 GiB |
| RDS | `franchise-iac-mysql`, MySQL 8.4.13, `db.t4g.micro`, 20 GB cifrados, esquema `franchises`, acceso público deshabilitado |
| Credenciales | Contraseña del administrador generada y gestionada por RDS en Secrets Manager; rol ECS con acceso al secreto |
| CloudWatch | `/ecs/franchise-iac`, retención de 7 días |
| Red | HTTP 8080 público para la demostración; MySQL 3306 solo desde el grupo de seguridad de ECS |

El contenedor se ejecuta en el perfil `prod`. Recibe `DB_URL`, `DB_USERNAME` y `DB_PASSWORD` al iniciar; la contraseña no se guarda en el repositorio ni se requiere en los archivos de variables de Terraform. Flyway aplica las migraciones y Hibernate valida el esquema.

### Infraestructura como código

| Directorio | Responsabilidad |
|---|---|
| `terraform/ecr/` | Crea el repositorio ECR privado. |
| `terraform/` | Aprovisiona VPC, subredes, grupos de seguridad, RDS privado, credenciales administradas, IAM, logs y ECS Fargate. Utiliza la imagen existente de ECR. **Es el módulo del entorno publicado.** |
| `terraform/ecs/` | Alternativa independiente para reutilizar un RDS y ECR existentes. |

El plan del módulo raíz revisado el 21 de diciembre de 2026 propuso **20 recursos nuevos, 0 cambios y 0 eliminaciones**. Tras aplicarlo, el estado de Terraform contiene los 20 recursos administrados, incluida la instancia `aws_db_instance.mysql`. La consulta AWS CLI confirmó MySQL 8.4.13 disponible y privado, y ECS con servicio ACTIVE, 1 tarea deseada y 1 en ejecución.

La actualización a la versión `1.2` se planificó con 1 recurso a añadir, 1 a modificar y 1 a reemplazar (definición de tarea ECS). RDS y la red no formaron parte de los cambios. AWS CLI confirmó el servicio ACTIVE, con una tarea deseada y una en ejecución en la revisión 2.

Para reproducir la configuración y el despliegue, consultar [despliegue AWS](docs/aws-deployment.md). Los módulos utilizan estados independientes. No registrar archivos de estado, planes ni credenciales en Git.

### Consultar la URL pública

Desde el módulo raíz ya aplicado, usar un perfil AWS autorizado:

```powershell
$cluster = terraform output -raw ecs_cluster
$service = terraform output -raw ecs_service
$region = "us-east-2"

aws ecs describe-services --cluster $cluster --services $service --region $region --query "services[0].{Status:status,Desired:desiredCount,Running:runningCount,Pending:pendingCount}"
$task = aws ecs list-tasks --cluster $cluster --service-name $service --desired-status RUNNING --region $region --query "taskArns[0]" --output text
$eni = aws ecs describe-tasks --cluster $cluster --tasks $task --region $region --query "tasks[0].attachments[].details[] | [?name=='networkInterfaceId'].value | [0]" --output text
$publicIp = aws ec2 describe-network-interfaces --network-interface-ids $eni --region $region --query "NetworkInterfaces[0].Association.PublicIp" --output text
Invoke-RestMethod "http://${publicIp}:8080/actuator/health"
Start-Process "http://${publicIp}:8080/swagger-ui/index.html"
```

Consultar la IP solo cuando exista una tarea en ejecución. El endpoint de salud debe devolver `{"status":"UP"}`. La dirección informada para la demostración es `13.184.61.15`; puede cambiar si se sustituye la tarea.

### Observabilidad y seguridad

```powershell
aws logs tail /ecs/franchise-iac --since 10m --region us-east-2
aws ecs describe-services --cluster franchise-iac --services franchise-iac-service --region us-east-2 --query "services[0].events[0:5].message"
```

- La API está expuesta temporalmente por HTTP sin autenticación para evaluación; utilizar datos ficticios. Para producción se requerirían autenticación, HTTPS, endpoint estable y controles adicionales.
- RDS es privado y el tráfico MySQL se limita al grupo de seguridad de ECS. Las credenciales se gestionan en Secrets Manager. El stack de demostración usa la cuenta administradora para facilitar la migración inicial; para producción separar roles de migración y de aplicación, y verificar la identidad TLS del servidor.
- La única tarea ECS tiene una IP dinámica; no se utiliza balanceador.
- RDS, Fargate, ECR, Secrets Manager, IPv4 y logs pueden consumir créditos o generar costos. Para retirar recursos, revisar el plan de destrucción del estado correspondiente. No destruir ECR mientras el entorno lo utiliza. El RDS del módulo raíz es de demostración y no conserva snapshot final al destruirlo.

## Cobertura de la prueba

| Criterio | Implementación |
|---|---|
| Spring Boot y seis endpoints obligatorios | Java 21, Spring Boot y operaciones REST verificadas. |
| Persistencia cloud | RDS MySQL privado disponible y conectado a la API desplegada. |
| Docker | Dockerfile multi-stage y Docker Compose. |
| Programación funcional | Optional, referencias a métodos y Streams. |
| Tres endpoints opcionales de renombrado | Implementados. |
| Listados complementarios | Franquicias, sucursales por franquicia y productos por sucursal. |
| Infraestructura como código para persistencia | RDS realmente aprovisionado con `terraform apply`, registrado en el estado. |
| Despliegue completo en la nube | ECR, ECS Fargate, VPC, RDS, Secrets Manager y CloudWatch. |
| Repositorio público y documentación | [Repositorio GitHub](https://github.com/JhonLara/challenge-backend-franchise) con instrucciones de ejecución y CI. |

La validación inicial registró 15 pruebas JUnit sin fallos. Los tres listados amplían la suite a 25 pruebas (16 unitarias y 9 de integración). La imagen 1.2 está publicada y su tarea ECS está en ejecución; el reporte de la suite ampliada y de las 16 solicitudes permite comprobar los resultados de la versión actual. El workflow Backend CI registró dos ejecuciones exitosas para los commits inicial y de documentación. Las comprobaciones funcionales y sus resultados esperados se detallan en los archivos enlazados abajo. Consultar [verificación](docs/verification.md) para los resultados y su alcance.

## Documentación adicional

- [Arquitectura y decisiones técnicas](docs/architecture.md).
- [Despliegue AWS](docs/aws-deployment.md).
- [Verificación funcional y técnica](docs/verification.md).
- [Colección Postman](docs/Franchise_Management_API.postman_collection.json).
- [Solicitudes HTTP de IntelliJ](docs/requests.http).
- [Configuración alternativa ECS con RDS existente](terraform/ecs/README.md).
