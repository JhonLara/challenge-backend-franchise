# Guía de sustentación y práctica

## Explicación breve del proyecto

"Construí una API REST con Java 21 y Spring Boot para administrar franquicias, sucursales y productos. Separé el dominio de la infraestructura mediante puertos y adaptadores. El servicio aplica lógica transaccional; JPA administra persistencia. Utilicé Flyway para mantener el esquema de forma versionada, H2 para ejecutar localmente y MySQL para contenedores y AWS. Para el producto con mayor stock por sucursal, utilicé una proyección JPQL con una subconsulta NOT EXISTS, de modo que solo se retornan los resultados necesarios."

## Dónde está cada responsabilidad

| Concepto | Archivo | Cómo lo explicarías |
|---|---|---|
| Abstracción / DIP | domain/port/InventoryRepository.java | El caso de uso depende de una interfaz, no de JPA. |
| SRP | InventoryService, controllers, adapter | Cada componente realiza una responsabilidad diferenciada. |
| Inmutabilidad | domain/model/Product.java | Un cambio de stock retorna un nuevo record. |
| Validación | NameRequest, StockRequest, DomainRules | Protejo la frontera HTTP y las invariantes del dominio. |
| Transacciones | InventoryService.java | Una operación de negocio se completa o revierte como unidad. |
| Concurrencia | ProductEntity.java | @Version detecta cambios competidores sobre la misma versión. |
| Programación funcional | JpaInventoryAdapter, InventoryService, ApiExceptionHandler | Optional.map/filter/orElseThrow y Streams reemplazan lógica imperativa repetitiva. |
| Optimización | ProductJpaRepository.java | Una consulta proyecta líderes por sucursal; no materializa todos los productos. |
| Migraciones | V1__create_inventory.sql | El esquema es reproducible y no depende de ddl-auto update. |
| Pruebas | InventoryServiceTest, InventoryApiTest | Aíslo reglas y verifico HTTP, JPA y BD de forma integrada. |

## Preguntas probables

**¿Por qué arquitectura hexagonal y no microservicios?**  
El problema representa un dominio único. Una aplicación modular simplifica transacciones y despliegue. Los puertos y adaptadores desacoplan la persistencia y facilitan las pruebas. No es una necesidad distribuir un dominio tan pequeño.

**¿Por qué MySQL en lugar de DynamoDB?**  
Los datos tienen relaciones y reglas de integridad claras. La consulta de máximos por sucursal es natural en un motor relacional. DynamoDB exigiría modelar patrones de acceso, agregados o índices específicos. MySQL es suficiente para el volumen no especificado.

**¿Por qué H2 local?**  
Permite ejecutar sin infraestructura y realizar integración básica con JPA. No es idéntico a MySQL: para verificar compatibilidad real se incluye Docker Compose y CI con MySQL.

**¿Por qué no WebFlux?**  
El enunciado permite enfoque funcional o reactivo. La solución usa JPA, que es bloqueante. WebFlux no aportaría ventajas claras sin elegir también un driver reactivo y revisar toda la cadena.

**¿Cómo optimizaste la consulta de mayor stock?**  
Uso NOT EXISTS para descartar cualquier candidato si hay otro producto con más stock en esa sucursal o con igual stock y menor ID. El índice compuesto ayuda. Evito cargar colecciones y el problema N+1. Para volúmenes reales mediría con EXPLAIN y compararía con una window function.

**¿Qué ocurre con empates y sucursales vacías?**  
Se elige menor ID en empate; sucursales sin productos no aparecen. Son decisiones explícitas porque no se especifica el caso. Si el negocio exige retornar todos los empatados o incluir sucursales vacías, modificaría la consulta y las pruebas.

**¿Cómo manejas stock concurrente?**  
La escritura usa transacciones y optimistic locking con @Version. Si se solapan dos escrituras sobre la misma versión, una falla con 409. Si se cambia el requisito a decrementos de inventario, usaría una actualización atómica condicionada al stock disponible o un bloqueo adecuado, y probaría concurrencia. Un PATCH absoluto no es una venta.

**¿Qué harías para producción?**  
Validación de token y roles con Spring Security, HTTPS, throttling, permisos mínimos, secretos, trazas, métricas, alertas; pruebas de concurrencia y performance, políticas de backup y despliegue canary/rolling.

## Simulación de 75 minutos

1. 0–10 min: revisar requisitos y crear Spring Initializr.
2. 10–25 min: crear modelos, relaciones y repositorios; configurar H2.
3. 25–45 min: implementar CRUD requerido y lógica de servicio.
4. 45–55 min: resolver máximos por sucursal y discutir empates.
5. 55–65 min: escribir tests de éxito y error.
6. 65–75 min: Swagger, documentación y demostración.

Son tiempos sugeridos para practicar; no representan el tiempo real de trabajo del repositorio.

## Variantes de prueba en vivo

- Agregar incremento/decremento de stock con reglas para evitar cantidades negativas.
- Retornar todos los productos empatados en máximo stock.
- Filtrar por stock mínimo y paginar.
- Agregar búsqueda de sucursal o producto por nombre.
- Implementar endpoint GET de la franquicia con sus sucursales usando proyección o un DTO.
- Simular un concurrent update y comprobar 409.
- Sustituir persistencia por otra implementación del puerto.
- Reimplementar el endpoint de mayor stock usando Streams para un conjunto pequeño y contrastar eficiencia con JPQL.

Practica primero sin copiar código, luego revisa las diferencias y verifica con tests. Personaliza la explicación a decisiones que entiendas y a experiencia que realmente hayas tenido.
