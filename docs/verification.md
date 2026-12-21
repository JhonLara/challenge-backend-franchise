# Verificación funcional y técnica

## Resultados de validación

Fecha de consolidación: 21 de diciembre de 2026.

| Entorno / comprobación | Resultado |
|---|---|
| JDK 21, JUnit 5 y Mockito | 10 pruebas unitarias correctas. |
| Spring Boot, MockMvc, Flyway y H2 | 5 pruebas de integración correctas. |
| Aplicación ejecutada con perfil local | Health UP y smoke test de los nueve endpoints de negocio satisfactorio. |
| Perfil prod con MySQL en Amazon RDS | Conexión y pruebas funcionales realizadas desde el entorno local. El stock negativo devuelve HTTP 400. |
| Docker | Imagen multi-stage construida; arranque tanto con H2 como con perfil prod conectado a RDS. |
| Terraform | Módulo raíz validado; plan de 20 recursos nuevos, 0 modificaciones y 0 eliminaciones. Estado tras aplicar: 20 recursos administrados, incluido `aws_db_instance.mysql`. ECR se aprovisionó previamente mediante su módulo independiente. |
| ECR | Imagen Linux AMD64 1.2 publicada con estado ACTIVE. |
| RDS nuevo | `franchise-iac-mysql`, disponible, MySQL 8.4.13, `Public: false`. |
| ECS Fargate | Servicio `franchise-iac-service` ACTIVE; Desired 1, Running 1, Pending 0; revisión `franchise-iac:2`. |
| Actualización Terraform | Plan revisado: 1 a añadir, 1 a modificar y 1 a reemplazar (definición de tarea ECS). RDS y red sin cambios. |
| Pruebas públicas | Se confirmó el funcionamiento del despliegue inicial con health y Postman. La revisión 2 está en ejecución; utilizar la colección ampliada para comprobar individualmente los 12 endpoints. |
| GitHub | Workflow Backend CI con dos ejecuciones exitosas observadas: implementación inicial y actualización de documentación. Los commits posteriores deben comprobarse en Actions. |

Total de pruebas automatizadas ejecutadas en la validación de la versión inicial: **15, sin fallos**. Con los listados complementarios se añadieron 10 casos (6 unitarios y 4 de integración), para un total de 25. La versión 1.2 está publicada en ECR y en ejecución en ECS; no se incluye un reporte de ejecución de los 25 casos ampliados. El módulo Terraform raíz se aplicó para el entorno publicado, incluyendo RDS privado. Durante la primera verificación con MySQL 8.4 se observó una advertencia de compatibilidad de Flyway; la migración presente se validó correctamente.

## Reproducción de las pruebas

### Automatizadas

Desde la raíz del repositorio (PowerShell):

```powershell
.\mvnw.cmd clean verify
```

En Linux/macOS: `./mvnw clean verify`.

- **InventoryServiceTest:** validación de dominio, creación, actualización, eliminación y pertenencia de productos, simulando el puerto de persistencia; listados y validación del recurso padre.
- **InventoryApiTest:** ciclo de inventario, los tres renombrados, mayor stock por sucursal y desempates, recursos no encontrados, solicitudes inválidas, OpenAPI, health, listados ordenados y filtrados por padre, listas vacías e IDs inválidos.

### Funcionales

Importar la [colección Postman](Franchise_Management_API.postman_collection.json) o ejecutar [requests.http](requests.http) desde IntelliJ IDEA, en el orden indicado.

| Entorno | Variable baseUrl |
|---|---|
| Local | `http://localhost:8080/api/v1` |
| AWS (IP informada el 21 de diciembre de 2026) | `http://13.184.61.15:8080/api/v1` |

Si ECS reemplaza la tarea, utilizar la IP pública vigente. Cada ejecución crea su propia franquicia, sucursal y dos productos; conserva la franquicia, la sucursal y uno de los productos después de la eliminación de prueba.

| Caso | Resultado esperado |
|---|---|
| Crear franquicia, sucursal y productos | HTTP 201 e identificadores generados. |
| Consultar mayor stock inicial | HTTP 200; producto con stock 80. |
| Actualizar stock del primer producto a 100 | HTTP 200; nuevo líder con stock 100. |
| Renombrar franquicia, sucursal y producto | HTTP 200; nombres actualizados. |
| Enviar stock negativo | HTTP 400; no se altera el stock. |
| Eliminar el primer producto | HTTP 204. |
| Consultar mayor stock después de eliminar | HTTP 200; segundo producto con stock 80. |
| Listar franquicias | HTTP 200; incluye la franquicia creada y renombrada. |
| Listar sucursales | HTTP 200; incluye únicamente las sucursales de la franquicia. |
| Listar productos | HTTP 200; permanece el segundo producto. |

Las 16 solicitudes permiten ejecutar el flujo ampliado. Las 13 solicitudes originales fueron confirmadas por el desarrollador; los 3 listados adicionales están incluidos en la versión 1.2 desplegada. La ejecución de las 16 solicitudes permite verificar la revisión actual. Para una verificación reproducible del detalle de cada caso, ejecutar Collection Runner y consultar las aserciones de la colección.

### Smoke test

Desde Git Bash, Linux o macOS, con curl y Python 3 disponibles:

```bash
bash scripts/smoke.sh http://localhost:8080
```

Reemplazar la URL por la IP pública vigente para repetirlo en AWS. El script genera datos de prueba; no ejecutarlo contra una base de datos con información real.
