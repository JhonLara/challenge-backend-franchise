# Despliegue en AWS

## Entorno de demostración

El entorno publicado se aprovisionó en AWS Ohio (`us-east-2`) mediante Terraform. Amazon ECR almacena la imagen de la aplicación; ECS Fargate la ejecuta dentro de una VPC propia. Amazon RDS MySQL se aprovisiona en subredes privadas y gestiona las credenciales con AWS Secrets Manager.

```mermaid
flowchart LR
    Client[Cliente HTTP] -->|8080| ECS[ECS Fargate]
    ECR[ECR privado] -->|Imagen por digest| ECS
    SM[Secrets Manager] -->|Credenciales RDS| ECS
    ECS -->|3306 - JDBC cifrado| RDS[(RDS MySQL privado)]
    ECS --> CW[CloudWatch Logs]
```

| Recurso | Configuración verificada o definida |
|---|---|
| Región | `us-east-2` |
| VPC | `10.20.0.0/16`, dos subredes públicas y dos privadas para RDS |
| ECR | `franchise-api`, etiqueta `1.2`, Linux AMD64 |
| ECS | Clúster `franchise-iac`, servicio `franchise-iac-service`, revisión `franchise-iac:2`, una tarea de 0.5 vCPU y 1 GiB |
| RDS | `franchise-iac-mysql`, MySQL 8.4.13, `db.t4g.micro`, 20 GB cifrados, no público |
| Credenciales | Contraseña administrada por RDS en Secrets Manager e inyectada por ECS |
| Logs | `/ecs/franchise-iac`, retención de 7 días |

IP pública de la revisión 2 informada el 21 de diciembre de 2026: `13.184.61.15`.

- Swagger: [Swagger UI](http://13.184.61.15:8080/swagger-ui/index.html)
- Health: [Actuator health](http://13.184.61.15:8080/actuator/health)
- OpenAPI: [OpenAPI JSON](http://13.184.61.15:8080/v3/api-docs)
- API base: `http://13.184.61.15:8080/api/v1`

Digest de la imagen publicada: `sha256:f53df2e9dcc6a67a6d3cc3ec8104ed652aacea62c5e21c2ad53a9514fde43ed9`. Estado ECR: ACTIVE. ECS confirmó ACTIVE, Desired 1, Running 1, Pending 0 y revisión `franchise-iac:2`.

La IP es dinámica; consultar la [URL vigente](../README.md#consultar-la-url-pública) si cambia.

## Reproducir el aprovisionamiento

### Publicar imagen en ECR

Configurar AWS CLI con credenciales temporales y un perfil que tenga permisos para administrar los recursos. Los ejemplos están en PowerShell. Usar un perfil propio y autorizado; no se requieren credenciales de AWS para ejecutar las pruebas locales.

```powershell
$env:AWS_PROFILE = "franchise-tf"
$region = "us-east-2"
aws sts get-caller-identity
```

Si aún no existe el repositorio ECR, inicializar y revisar un plan en el módulo independiente:

```powershell
terraform -chdir=terraform/ecr init
terraform -chdir=terraform/ecr validate
terraform -chdir=terraform/ecr plan "-out=ecr.tfplan"
# Después de revisar y aprobar el plan:
terraform -chdir=terraform/ecr apply ecr.tfplan
```

Desde la raíz del repositorio, construir y publicar la imagen:

```powershell
$account = aws sts get-caller-identity --query Account --output text
$registry = "${account}.dkr.ecr.${region}.amazonaws.com"
$tag = "1.2"
docker build --platform linux/amd64 --provenance=false -t "franchise-api:$tag" .
cmd /c "aws ecr get-login-password --region $region | docker login --username AWS --password-stdin $registry"
docker tag "franchise-api:$tag" "$registry/franchise-api:$tag"
docker push --platform linux/amd64 "$registry/franchise-api:$tag"
```

El repositorio utiliza etiquetas inmutables. Si la etiqueta existe, reutilizarla o publicar con una nueva y ajustar la consulta posterior. Usar un gestor de credenciales compatible y no guardar tokens en Git.

### Aprovisionar VPC, RDS y ECS

```powershell
$digest = aws ecr describe-images --repository-name franchise-api --image-ids "imageTag=$tag" --region $region --query "imageDetails[0].imageDigest" --output text
$image = "$registry/franchise-api@$digest"

Set-Location terraform
terraform init
terraform fmt -check
terraform validate
terraform state list
```

Para una instalación nueva, utilizar un estado vacío y un nombre de proyecto que no colisione con recursos existentes. No copiar estados entre módulos. La instancia nueva parte de un esquema sin datos de negocio y Flyway aplica la migración al iniciar la aplicación.

```powershell
terraform plan "-out=iac.tfplan" "-var=aws_region=us-east-2" "-var=project_name=franchise-iac" "-var=container_image=$image" "-var=db_engine_version=8.4" "-var=allowed_api_cidr=0.0.0.0/0" "-var=allow_public_demo_api=true"
```

Revisar el plan y los costos antes de aplicar. El acceso público de la API es un opt-in exclusivo de demostración con datos ficticios; no concede acceso público a MySQL. Si es una prueba privada, especificar un CIDR restringido y no habilitar el opt-in.

```powershell
terraform apply "iac.tfplan"
terraform output
terraform state list
```

El aprovisionamiento ejecutado registró 20 recursos administrados y ninguna modificación o eliminación en el plan. No subir `iac.tfplan`, `terraform.tfstate`, `*.tfvars` locales ni contraseñas al repositorio.

### Verificar el servicio

```powershell
aws rds describe-db-instances --db-instance-identifier franchise-iac-mysql --region us-east-2 --query "DBInstances[0].{Status:DBInstanceStatus,Engine:Engine,Version:EngineVersion,Public:PubliclyAccessible}"
aws ecs describe-services --cluster franchise-iac --services franchise-iac-service --region us-east-2 --query "services[0].{Status:status,Desired:desiredCount,Running:runningCount,Pending:pendingCount}"
aws logs tail /ecs/franchise-iac --since 10m --region us-east-2
```

La comprobación efectuada devolvió RDS disponible, MySQL 8.4.13 y `Public: false`; ECS ACTIVE, Desired 1, Running 1, Pending 0. Consultar la IP pública mediante [el README](../README.md#consultar-la-url-pública) y ejecutar la [colección de pruebas](Franchise_Management_API.postman_collection.json) contra la URL vigente.

## Actualizar la imagen del entorno existente

Los tres GET adicionales no requieren nuevas tablas ni cambios en la infraestructura. La versión 1.2 ya incorpora los listados y está desplegada. Para publicar cambios posteriores, ejecutar primero `./mvnw clean verify` (o `.\mvnw.cmd clean verify` en Windows) y construir una etiqueta nueva no utilizada, por ejemplo 1.3.

Desde la raíz del mismo repositorio que conserva el estado Terraform del entorno `franchise-iac`, en PowerShell:

```powershell
$env:AWS_PROFILE = "franchise"
$region = "us-east-2"
$account = aws sts get-caller-identity --query Account --output text
$registry = "${account}.dkr.ecr.${region}.amazonaws.com"
$tag = "1.3"

docker build --platform linux/amd64 --provenance=false -t "franchise-api:$tag" .
cmd /c "aws ecr get-login-password --region $region | docker login --username AWS --password-stdin $registry"
docker tag "franchise-api:$tag" "$registry/franchise-api:$tag"
docker push --platform linux/amd64 "$registry/franchise-api:$tag"

$digest = aws ecr describe-images --repository-name franchise-api --image-ids "imageTag=$tag" --region $region --query "imageDetails[0].imageDigest" --output text
$image = "$registry/franchise-api@$digest"

# Si la versión del proveedor AWS no admite el perfil de AWS CLI directamente:
aws configure set credential_process "aws configure export-credentials --profile franchise --format process" --profile franchise-tf
aws configure set region us-east-2 --profile franchise-tf
$env:AWS_PROFILE = "franchise-tf"

terraform -chdir=terraform state list
terraform -chdir=terraform plan "-out=update.tfplan" "-var=aws_region=us-east-2" "-var=project_name=franchise-iac" "-var=container_image=$image" "-var=db_engine_version=8.4" "-var=allowed_api_cidr=0.0.0.0/0" "-var=allow_public_demo_api=true"
```

Detenerse si no existe el estado del despliegue vigente, falla algún comando o el plan propone reemplazar RDS, VPC o el clúster. Mantener los demás valores del despliegue original y comprobar que el cambio se limita a una nueva revisión de la definición de tarea y la actualización del servicio ECS (además de las lecturas de datos). Solo tras revisar el plan:

```powershell
terraform -chdir=terraform apply update.tfplan
aws ecs wait services-stable --cluster franchise-iac --services franchise-iac-service --region $region
```

La actualización de 1.1 a 1.2 registró 1 recurso a añadir, 1 a modificar y 1 a reemplazar (definición de tarea); se conservó RDS. La consulta posterior confirmó la revisión 2 en ejecución.

Consultar nuevamente la IP de la tarea según el README, comprobar `/actuator/health` y ejecutar las 16 solicitudes de Postman. La IP pública puede cambiar al reemplazar la tarea; actualizar los enlaces documentados si ocurre. No subir el plan ni el estado Terraform a Git.

## Seguridad, disponibilidad y retirada

- La API HTTP no incorpora autenticación ni HTTPS. Exponerla solo durante la demostración, con datos ficticios. Para producción incorporar autenticación, dominio estable, HTTPS, autenticación TLS del servidor de BD y alta disponibilidad.
- RDS es privado y su regla MySQL permite tráfico desde el grupo de seguridad de ECS. La contraseña se administra en Secrets Manager; el contenedor de demostración usa la cuenta administradora para la migración inicial. En producción deben separarse los permisos de migración y aplicación. Si se rota el secreto, iniciar una tarea que reciba los nuevos valores.
- Los recursos pueden consumir créditos o generar costos. El módulo raíz no administra el repositorio ECR ni la instancia RDS creada manualmente en el entorno inicial.
- Eliminar la infraestructura únicamente después de la evaluación y de revisar el estado y plan de destrucción. El RDS de demostración se configuró sin snapshot final al destruirlo. No destruirlo si se necesitan sus datos. No eliminar ECR mientras este entorno dependa de su imagen.

## Alternativa: reutilizar un RDS existente

El módulo independiente [`terraform/ecs/`](../terraform/ecs/README.md) permite desplegar ECS contra un RDS existente, utilizando SSM Parameter Store. Fue útil para la primera validación funcional, pero **no es el entorno principal publicado**. El estado de ese módulo y el estado de ECR deben mantenerse separados del módulo raíz. No aplicar la alternativa ni retirar recursos anteriores sin verificar los estados, dependencias y datos que se desean conservar.
