# Franchise Management API

API REST para gestionar franquicias, sucursales y productos. Implementada con Java 21, Spring Boot, JPA, Flyway y arquitectura hexagonal ligera. El entorno local usa H2; MySQL se utiliza con Docker Compose o AWS RDS. La aplicación también se desplegó en Amazon ECS Fargate mediante Terraform, con la imagen almacenada en Amazon ECR y persistencia en RDS MySQL.

## Acceso al despliegue de demostración

La API se ejecuta en AWS (Ohio, `us-east-2`), sin depender de que el equipo local esté encendido. IP pública informada al momento de documentar el despliegue (21 de diciembre de 2026): `13.59.190.142`.

| Recurso | URL pública |
|---|---|
| Swagger UI | [Abrir Swagger](http://13.59.190.142:8080/swagger-ui/index.html) |
| OpenAPI JSON | [Consultar OpenAPI](http://13.59.190.142:8080/v3/api-docs) |
| Health | [Consultar estado de la API](http://13.59.190.142:8080/actuator/health) |
| API REST (URL base) | `http://13.59.190.142:8080/api/v1` |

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

Base: `/api/v1`. Cuerpo JSON y códigos HTTP:

| Método | Ruta | Cuerpo | Éxito |
|---|---|---|---|
| POST | /franchises | {"name":"Cadena"} | 201 |
| POST | /franchises/{id}/branches | {"name":"Armenia"} | 201 |
| POST | /branches/{id}/products | {"name":"Portátil","stock":50} | 201 |
| DELETE | /branches/{id}/products/{productId} | — | 204 |
| PATCH | /products/{id}/stock | {"stock":100} | 200 |
| GET | /franchises/{id}/max-stock | — | 200 |
| PATCH | /franchises/{id}/name | {"name":"Nueva cadena"} | 200 |
| PATCH | /branches/{id}/name | {"name":"Pereira"} | 200 |
| PATCH | /products/{id}/name | {"name":"Nuevo producto"} | 200 |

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

Importar la colección `Franchise_Management_API.postman_collection.json` entregada con las pruebas y configurar su variable `baseUrl`:

- Local: `http://localhost:8080/api/v1`.
- AWS: `http://13.59.190.142:8080/api/v1`.

Ejecutar la colección en orden con Run collection. Los scripts de Postman guardan los identificadores generados para las solicitudes posteriores. La colección contiene 13 solicitudes: creación de franquicia, sucursal y productos, consulta de mayor stock, modificación de stock, renombrados, validación negativa, eliminación y consultas de comprobación. La solicitud con stock negativo debe recibir HTTP 400.

## Pruebas automatizadas

```powershell
.\mvnw.cmd clean verify
```

- **InventoryServiceTest**: JUnit 5 y Mockito; reglas de dominio y casos de uso sin base de datos.
- **InventoryApiTest**: Spring Boot, MockMvc, Flyway y H2; ejercicios HTTP reales, integración con JPA, los nueve endpoints y escenarios de error.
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
    CLIENT[Cliente / Swagger / Postman] -->|HTTP 8080| ECS[Amazon ECS Fargate]
    ECR[Amazon ECR] -->|Imagen Docker| ECS
    SSM[SSM Parameter Store] -->|DB_PASSWORD| ECS
    ECS -->|JDBC MySQL con TLS| RDS[(Amazon RDS MySQL)]
    ECS --> LOG[Amazon CloudWatch Logs]
    TF[Terraform] -.-> ECR
    TF -.-> ECS
```

| Componente | Configuración de la demostración |
|---|---|
| Región | us-east-2 (Ohio) |
| ECR | Repositorio privado `franchise-api`, etiquetas inmutables; imagen `1.1` (Linux x86_64) |
| ECS Fargate | Clúster `franchise-api-demo`, servicio `franchise-api-demo-service`, una tarea de 0.5 vCPU y 1 GiB |
| RDS | MySQL 8.4, instancia `db.t4g.micro`, esquema `franchises` |
| SSM Parameter Store | Parámetro `/franchise-api/db-password`, tipo SecureString, nivel Standard |
| IAM | Rol de ejecución de ECS para ECR, CloudWatch y lectura del parámetro |
| CloudWatch | Grupo `/ecs/franchise-api-demo`, retención de 7 días |
| Red | Tarea con IP pública y puerto 8080, acceso IPv4 público; regla independiente para MySQL desde el grupo de seguridad de ECS |

El contenedor utiliza `SPRING_PROFILES_ACTIVE=prod` y las variables `DB_URL`, `DB_USERNAME` y `DB_PASSWORD`. Spring Boot recibe la contraseña directamente desde Parameter Store al iniciar la tarea; no se incluye su valor en la imagen ni en el código. Flyway controla las migraciones del esquema y Hibernate valida su estructura.

### Organización de Terraform

| Directorio | Alcance |
|---|---|
| `terraform/ecr/` | Aprovisionamiento independiente del repositorio de imágenes privadas. |
| `terraform/ecs/` | Despliegue ECS con una instancia RDS y un repositorio ECR existentes. Consulta los recursos mediante data sources; crea el servicio, roles, logs y reglas de seguridad. |
| `terraform/` | Alternativa desde cero: VPC propia, RDS privado, secreto administrado por RDS y ECS. No aplicar sobre este despliegue: crearía otra base de datos. |

La demostración ejecutada utilizó un RDS creado previamente desde la consola de AWS. ECR y ECS se aprovisionaron con Terraform. La alternativa que aprovisiona RDS mediante Terraform está implementada, pero no se ejecutó para no duplicar la base de datos existente.

### Aprovisionamiento y despliegue con recursos existentes

Los comandos siguientes se ejecutan en PowerShell desde la raíz del repositorio. Se necesita una cuenta AWS autorizada, AWS CLI, Docker Desktop y Terraform. Utilizar un perfil local con credenciales temporales, nunca claves permanentes dentro del repositorio. Si se utiliza el flujo de autenticación con `aws login`, el perfil `franchise-tf` puede configurarse con `credential_process` apuntando al perfil de sesión `franchise`:

```powershell
aws login --profile franchise --region us-east-2
aws configure set credential_process "aws configure export-credentials --profile franchise --format process" --profile franchise-tf
aws configure set region us-east-2 --profile franchise-tf
$env:AWS_PROFILE = "franchise-tf"
aws sts get-caller-identity
```

1. Crear ECR con el módulo independiente:

   ```powershell
   terraform -chdir=terraform/ecr init
   terraform -chdir=terraform/ecr validate
   terraform -chdir=terraform/ecr plan "-out=ecr.tfplan"
   # Revisar el plan antes de aplicar.
   terraform -chdir=terraform/ecr apply ecr.tfplan
   ```

2. Construir, etiquetar y publicar la imagen en ECR:

   ```powershell
   $accountId = aws sts get-caller-identity --query Account --output text
   $registry = "$accountId.dkr.ecr.us-east-2.amazonaws.com"
   docker build --platform linux/amd64 -t franchise-api:1.1 .
   cmd /c "aws ecr get-login-password --region us-east-2 | docker login --username AWS --password-stdin $registry"
   docker tag franchise-api:1.1 "$registry/franchise-api:1.1"
   docker push --platform linux/amd64 "$registry/franchise-api:1.1"
   ```

   Usar una etiqueta nueva si la anterior ya existe. En Docker 27.5, la publicación de una sola plataforma permite evitar conflictos con los manifiestos adicionales de procedencia. Si el administrador de credenciales de Windows no admite el token temporal de ECR, utilizar un credential helper compatible con ECR; como alternativa de práctica se puede usar una configuración de Docker temporal fuera del proyecto y eliminarla inmediatamente después del push. Nunca registrar el token ni guardarlo en Git.

3. Preparar el RDS existente y crear el usuario de aplicación con privilegios mínimos sobre el esquema. Los permisos de lectura y escritura son suficientes para ejecutar la API sobre el esquema ya migrado; ejecutar las migraciones futuras mediante un usuario de migración con permisos DDL adecuados. Crear desde la consola de Systems Manager el SecureString Standard `/franchise-api/db-password` utilizando la clave administrada `alias/aws/ssm` y la contraseña del usuario, sin introducirla en Terraform.

4. Copiar y completar las variables locales de ECS. Es necesario indicar el grupo de seguridad asociado a RDS y las subredes públicas de su VPC (con ruta a un Internet Gateway); verificar que correspondan a los recursos de la cuenta.

   ```powershell
   Copy-Item terraform/ecs/terraform.tfvars.example terraform/ecs/terraform.tfvars
   ```

   Campos a configurar:

   ```hcl
   aws_region            = "us-east-2"
   rds_identifier        = "database-1"
   rds_security_group_id = "sg-REEMPLAZAR"
   public_subnet_ids     = ["subnet-REEMPLAZAR"]
   db_username          = "franchise_app"
   image_tag            = "1.1"
   allowed_api_cidr     = "0.0.0.0/0"
   ```

   El CIDR público se utiliza para que los evaluadores puedan probar la API sin registrar su dirección IP. No es una configuración de producción.

5. Validar Terraform y desplegar ECS:

   ```powershell
   terraform -chdir=terraform/ecs init
   terraform -chdir=terraform/ecs validate
   terraform -chdir=terraform/ecs plan "-out=ecs.tfplan"
   # Comprobar que no se creen, modifiquen o eliminen instancias RDS.
   terraform -chdir=terraform/ecs apply ecs.tfplan
   ```

   Consultar también [la guía del módulo ECS](terraform/ecs/README.md). La [guía de infraestructura desde cero](docs/aws-deployment.md) describe únicamente la alternativa del módulo raíz y no debe ejecutarse si ya existe RDS.

### Consultar la URL pública

Una vez desplegada la tarea, obtener la IP con AWS CLI. Los comandos descubren la tarea actual dinámicamente para no depender de una IP o un ID anterior:

```powershell
$cluster = "franchise-api-demo"
$service = "franchise-api-demo-service"
$region = "us-east-2"

aws ecs describe-services --cluster $cluster --services $service --region $region --query "services[0].{Status:status,Desired:desiredCount,Running:runningCount,Pending:pendingCount}"

$task = aws ecs list-tasks --cluster $cluster --service-name $service --desired-status RUNNING --region $region --query "taskArns[0]" --output text
$eni = aws ecs describe-tasks --cluster $cluster --tasks $task --region $region --query "tasks[0].attachments[0].details[?name=='networkInterfaceId'].value | [0]" --output text
$publicIp = aws ec2 describe-network-interfaces --network-interface-ids $eni --region $region --query "NetworkInterfaces[0].Association.PublicIp" --output text

Invoke-RestMethod "http://${publicIp}:8080/actuator/health"
Start-Process "http://${publicIp}:8080/swagger-ui/index.html"
```

Ejecutar la consulta de IP cuando el servicio tenga una tarea Running. La respuesta de salud esperada es `{"status":"UP"}`. Postman debe utilizar la IP pública vigente como URL base; la dirección documentada es `http://13.59.190.142:8080/api/v1`. También se puede ejecutar el smoke test desde Git Bash:

```bash
bash scripts/smoke.sh http://13.59.190.142:8080
```

### Observabilidad y diagnóstico

```powershell
aws logs tail /ecs/franchise-api-demo --since 10m --region us-east-2
aws ecs describe-services --cluster franchise-api-demo --services franchise-api-demo-service --region us-east-2 --query "services[0].events[0:5].message"
```

Los logs del despliegue confirman inicio de Spring Boot 3.5.8 con Java 21, perfil `prod`, conexión HikariCP con MySQL 8.4.13, validación de la migración de Flyway y arranque de Tomcat en el puerto 8080. Flyway emitió una advertencia de compatibilidad de versión con MySQL 8.4; la migración existente fue validada correctamente. Una rotación o cambio de la contraseña de SSM requiere lanzar una tarea nueva con `--force-new-deployment`.

### Seguridad, disponibilidad y costos

- La API de demostración no implementa autenticación ni HTTPS. Al estar abierta a Internet, cualquier cliente puede modificar los datos expuestos. Utilizar únicamente datos ficticios y detener o restringir el servicio al finalizar la evaluación.
- La tarea ECS tiene una regla propia de acceso a MySQL. El módulo no elimina reglas previas de RDS: restringir las conexiones públicas a orígenes administrativos autorizados y al grupo de seguridad de ECS. No es necesario abrir MySQL a todo Internet para publicar la API.
- El transporte JDBC está cifrado con `sslMode=REQUIRED`; para producción usar verificación de identidad del servidor con el CA de RDS, además de autenticación, HTTPS, rotación, backups, monitoreo y alta disponibilidad.
- El despliegue usa una única tarea con IP pública dinámica y no incluye ALB ni dominio fijo; si aparece una nueva IP, volver a consultar la tarea.
- Fargate, RDS, IPv4 pública, ECR y CloudWatch pueden consumir créditos o generar costos según el plan de AWS. No publicar `terraform.tfstate`, `*.tfplan`, `terraform.tfvars`, archivos `.env` ni contraseñas.
- Para detener el consumo de cómputo de ECS, configurar `desired_count = 0` en las variables locales y aplicar un plan revisado en `terraform/ecs/`; esto no detiene RDS ni elimina ECR. Eliminar únicamente los recursos que ya no se necesiten, revisando previamente un plan de destrucción. No ejecutar `terraform destroy` desde otro módulo.

## Sustentación y práctica

Consultar [guía de entrevista](docs/interview-guide.md) para explicar arquitectura, patrones, SOLID, programación funcional, consulta de stock, transacciones y posibles cambios para el ejercicio en vivo.

## Cobertura de la prueba

| Criterio | Implementación y verificación |
|---|---|
| Spring Boot y seis endpoints obligatorios | Implementados; pruebas unitarias, de integración y funcionales locales. |
| Persistencia cloud | AWS RDS MySQL 8.4 conectado y probado con perfil prod. |
| Docker | Dockerfile multi-stage, usuario no root y Docker Compose; imagen construida y ejecutada contra RDS. |
| Programación funcional | Optional.map/filter/orElseThrow, method references, Streams para errores. |
| Tres endpoints de renombrado | Implementados y cubiertos por pruebas. |
| Infraestructura como código | ECR y ECS aprovisionados con Terraform; definición adicional para crear RDS desde cero (no aplicada). |
| Despliegue cloud completo | Imagen publicada en ECR, tarea ECS ejecutada y conexión comprobada con RDS; comprobación de arranque mediante CloudWatch. |
| Repositorio público | Código, documentación e infraestructura listos para publicar; verificar el repositorio remoto y CI. |

Se realizaron 15 pruebas JUnit satisfactorias y un smoke test de los nueve endpoints contra H2 durante la preparación. Además, se verificó el funcionamiento con RDS desde el entorno local y el arranque del contenedor desplegado en AWS. Para completar la comprobación funcional del entorno cloud, ejecutar las 13 solicitudes Postman contra la IP pública vigente.

## Documentación adicional

- [Ejemplos de solicitudes HTTP de IntelliJ](docs/requests.http).
- [Guía de sustentación técnica](docs/interview-guide.md).
- [Configuración ECS con RDS existente](terraform/ecs/README.md).
- [Alternativa de infraestructura desde cero](docs/aws-deployment.md).
