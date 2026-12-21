data "aws_caller_identity" "current" {}
data "aws_partition" "current" {}

data "aws_db_instance" "existing" {
  db_instance_identifier = var.rds_identifier
}

data "aws_security_group" "rds" {
  id = var.rds_security_group_id
}

data "aws_subnet" "public" {
  for_each = var.public_subnet_ids
  id       = each.value
}

data "aws_ecr_repository" "existing" {
  name = var.ecr_repository_name
}

data "aws_ecr_image" "api" {
  repository_name = data.aws_ecr_repository.existing.name
  image_tag       = var.image_tag
}

locals {
  image = "${data.aws_ecr_repository.existing.repository_url}@${data.aws_ecr_image.api.id}"
  db_password_parameter_arn = "arn:${data.aws_partition.current.partition}:ssm:${var.aws_region}:${data.aws_caller_identity.current.account_id}:parameter${var.db_password_parameter}"
}

resource "aws_security_group" "api" {
  name_prefix = "${var.project_name}-ecs-"
  description = "Public demo API on port 8080"
  vpc_id      = data.aws_security_group.rds.vpc_id

  lifecycle {
    precondition {
      condition     = contains(data.aws_db_instance.existing.vpc_security_groups, var.rds_security_group_id)
      error_message = "This security group must be attached to the existing RDS instance."
    }
    precondition {
      condition     = alltrue([for subnet in values(data.aws_subnet.public) : subnet.vpc_id == data.aws_security_group.rds.vpc_id])
      error_message = "ECS subnets must be in the existing RDS VPC."
    }
  }
}

resource "aws_vpc_security_group_ingress_rule" "api_http" {
  security_group_id = aws_security_group.api.id
  description       = "HTTP demo API"
  ip_protocol       = "tcp"
  from_port         = 8080
  to_port           = 8080
  cidr_ipv4         = var.allowed_api_cidr
}

resource "aws_vpc_security_group_egress_rule" "api_out" {
  security_group_id = aws_security_group.api.id
  description       = "Container pulls, AWS endpoints and MySQL"
  ip_protocol       = "-1"
  cidr_ipv4         = "0.0.0.0/0"
}

resource "aws_vpc_security_group_ingress_rule" "mysql_from_api" {
  security_group_id            = data.aws_security_group.rds.id
  description                  = "MySQL from franchise ECS tasks"
  ip_protocol                  = "tcp"
  from_port                    = data.aws_db_instance.existing.port
  to_port                      = data.aws_db_instance.existing.port
  referenced_security_group_id = aws_security_group.api.id
}

resource "aws_cloudwatch_log_group" "api" {
  name              = "/ecs/${var.project_name}-demo"
  retention_in_days = 7
}

resource "aws_ecs_cluster" "api" {
  name = "${var.project_name}-demo"
}

resource "aws_iam_role" "execution" {
  name = "${var.project_name}-demo-execution"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Principal = { Service = "ecs-tasks.amazonaws.com" }
      Action = "sts:AssumeRole"
    }]
  })
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:${data.aws_partition.current.partition}:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "read_password" {
  name = "read-db-password"
  role = aws_iam_role.execution.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["ssm:GetParameters"]
      Resource = local.db_password_parameter_arn
    }]
  })
}

resource "aws_ecs_task_definition" "api" {
  family                   = "${var.project_name}-demo"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.execution.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([{
    name      = "api"
    image     = local.image
    essential = true
    portMappings = [{
      containerPort = 8080
      protocol      = "tcp"
    }]
    environment = [
      { name = "SPRING_PROFILES_ACTIVE", value = "prod" },
      { name = "DB_URL", value = "jdbc:mysql://${data.aws_db_instance.existing.endpoint}/${var.db_name}?sslMode=REQUIRED" },
      { name = "DB_USERNAME", value = var.db_username },
      { name = "JAVA_TOOL_OPTIONS", value = "-XX:MaxRAMPercentage=65.0" }
    ]
    secrets = [{
      name      = "DB_PASSWORD"
      valueFrom = local.db_password_parameter_arn
    }]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        "awslogs-group"         = aws_cloudwatch_log_group.api.name
        "awslogs-region"        = var.aws_region
        "awslogs-stream-prefix" = "api"
      }
    }
  }])
}

resource "aws_ecs_service" "api" {
  name                               = "${var.project_name}-demo-service"
  cluster                            = aws_ecs_cluster.api.id
  task_definition                    = aws_ecs_task_definition.api.arn
  desired_count                      = var.desired_count
  launch_type                        = "FARGATE"
  platform_version                   = "1.4.0"
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.public_subnet_ids
    security_groups  = [aws_security_group.api.id]
    assign_public_ip = true
  }

  depends_on = [
    aws_iam_role_policy_attachment.execution,
    aws_iam_role_policy.read_password,
    aws_vpc_security_group_ingress_rule.api_http,
    aws_vpc_security_group_egress_rule.api_out,
    aws_vpc_security_group_ingress_rule.mysql_from_api,
  ]
}
