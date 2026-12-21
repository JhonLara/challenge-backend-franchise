# Publicar el ejercicio en tu repositorio

La distribución Git bundle preserva ramas y commits de este ejercicio:

```bash
git clone franchise-management-api.bundle franchise-management-api
cd franchise-management-api
git log --oneline --reverse
git status
```

El historial contiene etapas reales de construcción de la solución de práctica. Los commits iniciales tienen un autor genérico de práctica; para tus próximos commits, ajusta tu nombre y el correo que usas en GitHub:

```bash
git config user.name "Tu nombre"
git config user.email "Tu correo de GitHub"
```

En GitHub, crea un repositorio vacío llamado franchise-management-api (sin README, .gitignore ni licencia iniciales). Si el proceso exige acceso público, confirma que tienes autorización para publicar el ejercicio y que no incluyes el documento original de la empresa, datos privados ni credenciales.

```bash
git remote remove origin
git remote add origin https://github.com/TU_USUARIO/franchise-management-api.git
git push -u origin main
```

La distribución ZIP es una copia del código fuente sin historial. Si solo quieres abrir el proyecto o explorar el código, basta con extraerla e importar el pom.xml en IntelliJ. No necesitas usar ambos archivos.

Antes de la sustentación, realiza tus propios cambios, ejecuta las pruebas y registra commits con mensajes descriptivos. Declara el apoyo de IA si el proceso lo requiere. No alteres fechas de trabajo para simular un historial que no ocurrió.
