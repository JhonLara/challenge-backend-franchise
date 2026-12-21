# Despliegue en AWS

## Entorno de demostración implementado

La API se desplegó en AWS Ohio (`us-east-2`) mediante Amazon ECS Fargate y Amazon ECR, aprovisionados con Terraform. Utiliza una instancia Amazon RDS MySQL creada previamente desde la consola de AWS.

```mermaid
flowchart LR
    Client[Swagger / Postman / Cliente HTTP] -->|8080| ECS[ECS Fargate]
    ECR[ECR privado] -->|Imagen Linux x86_64| ECS
    SSM[SSM Parameter Store] -->|Contraseña de BD| ECS
    ECS -->|JDBC cifrado| RDS[(RDS MySQL)]
    ECS --> CW[CloudWatch Logs]
```

| Recurso | Configuración |
|---|---|
| Región | `us-east-2` |
| ECR | Repositorio `franchise-api`, imagen `1.1` |
| ECS | Clúster `franchise-api-demo`, servicio `franchise-api-demo-service` |
| Tarea | Fargate Linux x86_64, 0.5 vCPU, 1 GiB, puerto 8080 |
| RDS | MySQL 8.4.13, `db.t4g.micro`, esquema `franchises` |
| Credenciales | SecureString Standard `/franchise-api/db-password`; rol de ejecución limitado al parámetro |
| Logs | `/ecs/franchise-api-demo`, retención de 7 días |

La URL de la demostración informada el 21 de diciembre de 2026 es:

- Swagger: [http://13.59.190.142:8080/swagger-ui/index.html](http://13.59.190.142:8080/swagger-ui/index.html)
- Estado: [http://13.59.190.142:8080/actuator/health](http://13.59.190.142:8080/actuator/health)
- Base REST: `http://13.59.190.142:8080/api/v1`

La dirección IP es dinámica. Consultar el procedimiento en [README](../README.md#consultar-la-url-pública) si la tarea se reemplaza.

## Reproducción del despliegue existente

1. Configurar AWS CLI con credenciales temporales de una cuenta autorizada.
2. Aprovisionar ECR desde `terraform/ecr/` y publicar una imagen Docker Linux AMD64 con una etiqueta nueva.
3. Preparar el esquema MySQL en RDS; aplicar las migraciones con permisos adecuados. Configurar el usuario de aplicación con privilegios mínimos y guardar su contraseña en Parameter Store.
4. Configurar `terraform/ecs/terraform.tfvars` localmente usando el ejemplo del repositorio: grupo de seguridad de RDS, subredes públicas de su VPC, usuario y etiqueta de imagen. No registrar contraseñas ni archivos de estado, planes o variables locales en Git.
5. Ejecutar `terraform init`, `terraform validate` y `terraform plan` dentro de `terraform/ecs/`. Revisar el plan antes de aplicar. Este módulo no crea ni elimina la instancia RDS existente.
6. Verificar los eventos de ECS, la conexión a MySQL, los logs de inicio y el endpoint de salud; ejecutar la [colección Postman](Franchise_Management_API.postman_collection.json) contra la IP vigente.

Los comandos de aprovisionamiento están en el [README principal](../README.md#aprovisionamiento-y-despliegue-con-recursos-existentes) y la [guía ECS](../terraform/ecs/README.md).

## Seguridad y disponibilidad

La tarea de demostración es accesible por HTTP desde Internet para permitir la evaluación, sin autenticación. Usar exclusivamente datos ficticios. La regla de entrada MySQL creada por Terraform referencia el grupo de seguridad de ECS; las reglas previas del RDS no se modifican automáticamente. No es necesario abrir el puerto 3306 a Internet para consumir la API. Restringir el acceso directo de la base de datos a los orígenes administrativos autorizados y al grupo de ECS.

El perfil `prod` obtiene `DB_URL`, `DB_USERNAME` y `DB_PASSWORD` del entorno de la tarea. La conexión usa `sslMode=REQUIRED`; para producción se requiere verificar la identidad del servidor con el CA de RDS. El diseño de demostración no incluye HTTPS, autenticación, IP estable ni balanceador.

Para suspender el servicio, establecer `desired_count = 0` en el módulo ECS y aplicar un plan revisado. RDS y ECR seguirán existiendo y pueden consumir créditos o generar costos. Para eliminar ECS, revisar el plan de destrucción **solo en `terraform/ecs/`**. Los recursos ECR, RDS y el parámetro se gestionan por separado.

## Alternativa: infraestructura desde cero

El módulo raíz `terraform/` define una VPC, RDS privado con secreto administrado y un servicio ECS. **No se ejecutó en el despliegue documentado.** Es una alternativa independiente; no aplicar sobre el entorno anterior para evitar duplicar recursos. No reutilizar ni destruir recursos de una cuenta ajena o de otro entorno.

### Arquitectura alternativa

El task ECS Fargate tiene una IP pública para evitar los costos de un balanceador/NAT. Solo se permite el puerto 8080 desde un CIDR explícito; RDS está en subredes privadas y su security group permite MySQL desde ECS únicamente. La aplicación obtiene las credenciales desde el secreto generado por RDS. No ingresar contraseñas en Git ni en variables Terraform.

> AWS puede cobrar por RDS, ECS, Secrets Manager, ECR, IPv4 públicas y CloudWatch. Antes de aplicar, revisar el plan, estimar el costo de la región y comprobar permisos. Los recursos de demostración no tienen protección contra eliminación; `terraform destroy` elimina la base sin snapshot final. No usar datos reales.

### 1. Preparar cuenta y publicar imagen

Ejecutar los comandos en Bash (Git Bash o WSL en Windows), desde la raíz del repositorio. AWS CLI debe estar configurada con un perfil autorizado (preferiblemente SSO). Verificar con `aws sts get-caller-identity`.

```bash
export AWS_REGION=us-east-1 # Región de ejemplo del módulo raíz, no la del despliegue existente.
export AWS_PAGER=""
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
REPO=franchise-api
REGISTRY="$ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"
IMAGE="$REGISTRY/$REPO:1.0.0"

aws ecr create-repository --repository-name "$REPO" --region "$AWS_REGION"
# Si ya existe, omitir el comando anterior.
aws ecr get-login-password --region "$AWS_REGION" | docker login --username AWS --password-stdin "$REGISTRY"
docker build --platform linux/amd64 -t "$IMAGE" .
docker push --platform linux/amd64 "$IMAGE"
echo "$IMAGE"
```

Para asegurar inmutabilidad, se puede obtener el digest con `aws ecr describe-images` y usar el URI con @sha256.

### 2. Configurar y aprovisionar

```bash
cd terraform
cp terraform.tfvars.example terraform.tfvars
```

Editar las variables: región, CIDR de tu IP pública actual (IPv4 /32), URI de imagen ECR. No habilitar acceso a toda internet. Para hallar la IP, utilizar un servicio de consulta de IP de confianza, o consultar el administrador de red.

```bash
terraform init
terraform fmt -check
terraform validate
terraform plan -out=demo.tfplan
# Revisar cuidadosamente costos y cambios, antes de ejecutar:
terraform apply demo.tfplan
```

El estado local de Terraform contiene metadatos de infraestructura. No subirlo a Git; para trabajo en equipo, usar un backend remoto cifrado con controles de acceso.

### 3. Verificar que la API esté corriendo

```bash
CLUSTER=$(terraform output -raw ecs_cluster)
SERVICE=$(terraform output -raw ecs_service)
aws ecs wait services-stable --cluster "$CLUSTER" --services "$SERVICE" --region "$AWS_REGION"
TASK=$(aws ecs list-tasks --cluster "$CLUSTER" --service-name "$SERVICE" --desired-status RUNNING --query 'taskArns[0]' --output text --region "$AWS_REGION")
ENI=$(aws ecs describe-tasks --cluster "$CLUSTER" --tasks "$TASK" --query "tasks[0].attachments[0].details[?name=='networkInterfaceId'].value | [0]" --output text --region "$AWS_REGION")
PUBLIC_IP=$(aws ec2 describe-network-interfaces --network-interface-ids "$ENI" --query 'NetworkInterfaces[0].Association.PublicIp' --output text --region "$AWS_REGION")
curl -fsS "http://$PUBLIC_IP:8080/actuator/health"
echo "Swagger: http://$PUBLIC_IP:8080/swagger-ui/index.html"
cd ..
bash scripts/smoke.sh "http://$PUBLIC_IP:8080"
```

La IP puede cambiar al reiniciar el task; repetir estos comandos si es necesario. Si falla el inicio, revisar eventos del servicio ECS y logs en CloudWatch, incluyendo permisos ECR y del secreto, subnet y conexión RDS. Las credenciales expuestas al contenedor provienen de Secrets Manager; si el secreto rota, iniciar tasks nuevos para que reciban los nuevos valores.

### 4. Eliminar infraestructura de prueba

Solo cuando ya no necesites los datos:

```bash
cd terraform
terraform destroy
# El repositorio ECR se creó fuera de Terraform; eliminarlo solo si ya no es necesario.
# Eliminarlo desde la consola solo si es exclusivo de este entorno y no contiene imágenes necesarias.
```

La prueba define infraestructura para un entorno demostrativo, no una arquitectura productiva. Revisar que RDS, tasks ECS, IP y ECR se hayan eliminado en la consola para evitar costos posteriores.
