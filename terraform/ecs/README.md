# ECS demo with existing RDS and ECR

Independent Terraform root. Do not run the original parent Terraform root if the database already exists. This stack reads the existing RDS, ECR repository, image and VPC subnets; it creates an ECS service, IAM execution role, logs, API security group and an ingress rule on the existing RDS security group. It does not create, import or delete the database or the registry.

## Prerequisites
- AWS CLI temporary credentials (e.g. AWS_PROFILE=franchise-tf).
- Existing MySQL schema franchises, migrations already applied, and a database user (prefer a dedicated user with only the necessary schema privileges).
- Existing ECR image 1.1 for linux/amd64.
- Public subnets in the RDS VPC that route to an internet gateway (the task needs a public IP to pull the image and reach AWS services).
- In AWS Systems Manager Parameter Store in us-east-2, create a **Standard SecureString** parameter /franchise-api/db-password, encrypted with the default aws/ssm key. Set its value to the DB user's password through the console. Do not include that value in Terraform, Git, command history or screenshots. Only the parameter ARN enters the task definition and Terraform state.

Copy terraform.tfvars.example to terraform.tfvars; fill the resource IDs, DB user, and desired API CIDR. Do not commit the local tfvars, state or plan.

```powershell
terraform fmt
terraform init
terraform validate
terraform plan "-out=ecs.tfplan"
```

Review the plan. No RDS or VPC creation, replacement or deletion, and no ECR repository creation are expected. Only when you approve the plan, run terraform apply ecs.tfplan. The task may need a few minutes. Check ECS > Clusters > franchise-api-demo > Tasks and CloudWatch logs (/ecs/franchise-api-demo). The task networking details show its public IP. Verify http://PUBLIC_IP:8080/actuator/health and http://PUBLIC_IP:8080/swagger-ui/index.html. The public IP may change when the task restarts.

## Security and costs

The training API has no user authentication and is HTTP-only. The default API rule allows anyone to reach its endpoints and modify demo data. Use synthetic data, expose it only for the demo, and restrict the CIDR for private tests. For production, use HTTPS, authentication, a stable endpoint, and a database user with least privilege. MySQL uses encrypted transport (sslMode=REQUIRED); production should verify the server identity using the RDS CA certificate. This example adds only a security-group-to-security-group MySQL rule. It does not remove an existing overly broad ingress rule on the RDS group. After checking ECS connectivity, restrict any existing 0.0.0.0/0 MySQL rule to necessary trusted clients plus the ECS group. RDS is never created or destroyed by this stack.

Fargate compute, public IPv4, logs, ECR storage and RDS may consume credits. A FREE account may limit service availability. Do not upgrade the account just for this demo. To stop the ECS task, set desired_count = 0 and apply a reviewed plan; RDS/ECR and other services remain and may continue consuming credits. To remove only this ECS stack, review terraform plan -destroy and then use terraform destroy in this directory. Never run destroy in an unrelated Terraform root. Existing ECR, RDS and manually created SecureString are outside this stack.
