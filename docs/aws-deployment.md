# AWS: despliegue de la API

## Arquitectura de demostración

El task ECS Fargate tiene una IP pública para evitar los costos de un balanceador/NAT. Solo se permite el puerto 8080 desde un CIDR explícito; RDS está en subredes privadas y su security group permite MySQL desde ECS únicamente. La aplicación obtiene las credenciales desde el secreto generado por RDS. No ingresar contraseñas en Git ni en variables Terraform.

> AWS puede cobrar por RDS, ECS, Secrets Manager, ECR, IPv4 públicas y CloudWatch. Antes de aplicar, revisar el plan, estimar el costo de la región y comprobar permisos. Los recursos de demostración no tienen protección contra eliminación; `terraform destroy` elimina la base sin snapshot final. No usar datos reales.

## 1. Preparar cuenta y publicar imagen

Ejecutar los comandos en Bash (Git Bash o WSL en Windows), desde la raíz del repositorio. AWS CLI debe estar configurada con un perfil autorizado (preferiblemente SSO). Verificar con `aws sts get-caller-identity`.

```bash
export AWS_REGION=us-east-1
export AWS_PAGER=""
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
REPO=franchise-api
REGISTRY="$ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"
IMAGE="$REGISTRY/$REPO:1.0.0"

aws ecr create-repository --repository-name "$REPO" --region "$AWS_REGION"
# Si ya existe, omitir el comando anterior.
aws ecr get-login-password --region "$AWS_REGION" | docker login --username AWS --password-stdin "$REGISTRY"
docker build --platform linux/amd64 -t "$IMAGE" .
docker push "$IMAGE"
echo "$IMAGE"
```

Para asegurar inmutabilidad, se puede obtener el digest con `aws ecr describe-images` y usar el URI con @sha256.

## 2. Configurar y aprovisionar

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

## 3. Verificar que la API esté corriendo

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

## 4. Eliminar infraestructura de prueba

Solo cuando ya no necesites los datos:

```bash
cd terraform
terraform destroy
# El repositorio ECR se creó fuera de Terraform; eliminarlo solo si ya no es necesario.
aws ecr delete-repository --repository-name franchise-api --force --region "$AWS_REGION"
```

La prueba define infraestructura para un entorno demostrativo, no una arquitectura productiva. Revisar que RDS, tasks ECS, IP y ECR se hayan eliminado en la consola para evitar costos posteriores.
