# Verificación de la solución de práctica

## Comprobaciones realizadas

- Compilación de las clases Java de producción y de pruebas con JDK 21 mediante javac, utilizando las dependencias declaradas.
- Ejecución de JUnit Platform con JDK 21, JUnit 5, Mockito y pruebas integradas Spring Boot/H2: 15 pruebas correctas, 0 fallos.
- Inicio de la aplicación con Tomcat embebido y perfil local: actuator/health devolvió UP.
- Ejecución de scripts/smoke.sh contra el servidor local: éxito de los nueve endpoints de negocio.
- Terraform fmt -check e inicialización del proveedor AWS satisfactorias. La validación completa del proveedor no pudo realizarse en el entorno de preparación por restricciones de sockets Unix.

## Pendiente en tu entorno

- Ejecutar ./mvnw clean verify y confirmar el empaquetamiento.
- Ejecutar Docker Compose y verificar MySQL (la preparación no contaba con Docker).
- Ejecutar terraform validate/plan y desplegar en una cuenta AWS autorizada si se desean cubrir los puntos de nube. No se han creado recursos ni incurrido en costos de AWS.
- Publicar el repositorio y comprobar el workflow de CI.

Los resultados probados localmente corresponden a H2, no a una instancia RDS.
