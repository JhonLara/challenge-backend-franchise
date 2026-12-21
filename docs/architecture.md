# Arquitectura y decisiones técnicas

## Enfoque

La solución utiliza un monolito modular con arquitectura hexagonal ligera. El alcance de la API no requiere servicios distribuidos ni mensajería: franquicias, sucursales y productos forman un mismo modelo de inventario y comparten una base de datos relacional.

```mermaid
flowchart LR
    HTTP[Cliente HTTP] --> REST[Adaptadores REST]
    REST --> APP[InventoryService]
    APP --> DOM[Modelo de dominio]
    APP --> PORT[InventoryRepository]
    JPA[JpaInventoryAdapter] -. implementa .-> PORT
    JPA --> SPRING[Spring Data JPA]
    SPRING --> DB[(H2 / MySQL)]
```

| Componente | Responsabilidad |
|---|---|
| `domain/model` | Records inmutables de franquicia, sucursal, producto y proyección de stock; reglas de nombres y cantidades. |
| `domain/port` | Contrato de persistencia mediante `InventoryRepository`, independiente de JPA. |
| `application/service` | Casos de uso, validación de existencia y pertenencia, límites transaccionales. |
| `infrastructure/adapter/in/rest` | Controladores, DTOs de entrada, Bean Validation y tratamiento centralizado de errores. |
| `infrastructure/adapter/out/persistence` | Entidades JPA, repositorios Spring Data y transformación entre entidades y dominio. |

La inyección por constructor permite probar el servicio con un puerto simulado. El dominio no depende de Spring ni de JPA. Por simplicidad, los records de dominio también constituyen las respuestas de la API; los objetos JPA no salen del adaptador. Las transacciones se declaran en la capa de aplicación mediante Spring.

## Persistencia y consulta de stock

La relación entre franquicia, sucursal y producto se representa mediante claves foráneas. Flyway aplica las migraciones versionadas y Hibernate valida el esquema al iniciar. El perfil `local` utiliza H2; el perfil `prod` utiliza MySQL mediante variables de entorno. El despliegue cloud utiliza Amazon RDS.

La consulta de mayor stock devuelve un producto por sucursal con inventario:

- Se filtra por franquicia.
- La consulta JPQL usa una proyección y `NOT EXISTS` para descartar productos que tengan otro producto con mayor cantidad en la misma sucursal.
- En empate gana el producto de menor ID. Las sucursales sin productos se omiten.
- El índice compuesto `(branch_id, stock, id)` apoya la consulta. El plan de ejecución efectivo depende del motor y del volumen de datos.

Esta decisión evita recorrer sucursales desde Java y ejecutar una consulta por cada una. Para volúmenes mayores convendría medir la consulta y comparar alternativas con funciones de ventana en MySQL.

## Listados de inventario

Las operaciones GET adicionales reutilizan el servicio, el puerto y los adaptadores existentes. Las consultas derivadas filtran por ID del recurso padre y ordenan por ID; el listado global utiliza `Sort.by("id")`. Se transforman los resultados mediante Streams sin exponer entidades JPA. Validar primero la existencia del padre distingue entre un recurso inexistente (404) y una colección vacía (200). No requieren cambios en el esquema ni migraciones adicionales.

## Consistencia y contratos HTTP

- Los nombres no pueden estar vacíos ni superar 120 caracteres. El stock es un entero no negativo; PATCH reemplaza su valor, no representa una venta ni una operación incremental.
- La pertenencia del producto a una sucursal se valida antes de eliminarlo.
- `@Transactional` agrupa las operaciones de cada caso de uso. Las entidades usan `@Version` para detectar modificaciones concurrentes solapadas; no se implementa control de versión entre solicitudes independientes del cliente.
- Los errores se representan mediante `ProblemDetail` y códigos HTTP 400, 404 o 409, según corresponda.
- Se emplean `Optional.map`, `filter`, `orElseThrow`, referencias a métodos y Streams para transformación y validación, sin forzar programación funcional donde no aporta claridad.

## Operación

El Dockerfile multi-stage construye el JAR con Maven y lo ejecuta con Java 21 bajo un usuario no root. El despliegue en ECS Fargate utiliza una imagen de ECR referenciada por digest, RDS MySQL privado, credenciales administradas por RDS en AWS Secrets Manager y CloudWatch Logs. La VPC, RDS y ECS se aprovisionaron íntegramente con Terraform; ECR utiliza su módulo independiente. Véase [despliegue AWS](aws-deployment.md).

## Límites y evolución

La API es una demostración funcional: no incluye autenticación, HTTPS, balanceador, alta disponibilidad ni control de concurrencia mediante ETag. Se priorizó cumplir los casos de uso con una arquitectura mantenible y una configuración reproducible. En producción se añadirían esos controles, pruebas de carga, observabilidad, backups y un proceso de migración de esquema con permisos separados.
