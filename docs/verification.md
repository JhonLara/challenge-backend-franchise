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
| Terraform | Validación realizada y aprovisionamiento de ECR y ECS con recursos RDS existentes. |
| ECR | Publicación de la imagen Linux AMD64, etiqueta 1.1; imagen activa. |
| ECS Fargate | Arranque de la aplicación con perfil prod verificado; conexión HikariCP a MySQL 8.4.13 y migración Flyway validada. |
| GitHub | Repositorio público con workflow CI configurado; resultado del workflow no confirmado en esta verificación. |

Total de pruebas automatizadas ejecutadas en la preparación: **15, sin fallos**. El módulo Terraform raíz que crea RDS desde cero es una alternativa definida, no desplegada. Durante el arranque con MySQL 8.4 se observó una advertencia de compatibilidad de Flyway; la migración presente se validó correctamente.

## Reproducción de las pruebas

### Automatizadas

Desde la raíz del repositorio (PowerShell):

```powershell
.\mvnw.cmd clean verify
```

En Linux/macOS: `./mvnw clean verify`.

- **InventoryServiceTest:** validación de dominio, creación, actualización, eliminación y pertenencia de productos, simulando el puerto de persistencia.
- **InventoryApiTest:** ciclo de inventario, los tres renombrados, mayor stock por sucursal y desempates, recursos no encontrados, solicitudes inválidas, OpenAPI y health.

### Funcionales

Importar la [colección Postman](Franchise_Management_API.postman_collection.json) o ejecutar [requests.http](requests.http) desde IntelliJ IDEA, en el orden indicado.

| Entorno | Variable baseUrl |
|---|---|
| Local | `http://localhost:8080/api/v1` |
| AWS (IP informada el 21 de diciembre de 2026) | `http://13.59.190.142:8080/api/v1` |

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

Los 13 requests permiten repetir el flujo completo contra el despliegue público. **La ejecución completa de la colección contra ECS no está registrada como verificada**; la conexión a RDS y el inicio del servicio sí fueron comprobados.

### Smoke test

Desde Git Bash, Linux o macOS, con curl y Python 3 disponibles:

```bash
bash scripts/smoke.sh http://localhost:8080
```

Reemplazar la URL por la IP pública vigente para repetirlo en AWS. El script genera datos de prueba; no ejecutarlo contra una base de datos con información real.
