variable "aws_region" {
  type    = string
  default = "us-east-2"
}

variable "project_name" {
  type    = string
  default = "franchise-api"
}

variable "rds_identifier" {
  description = "Existing RDS instance. This stack does not create or delete it."
  type        = string
  default     = "database-1"
}

variable "rds_security_group_id" {
  description = "Existing security group attached to the RDS instance."
  type        = string
}

variable "public_subnet_ids" {
  description = "Existing subnets in the RDS VPC with a route to an internet gateway."
  type        = set(string)
  validation {
    condition     = length(var.public_subnet_ids) > 0
    error_message = "Provide at least one public subnet."
  }
}

variable "ecr_repository_name" {
  type    = string
  default = "franchise-api"
}

variable "image_tag" {
  type    = string
  default = "1.1"
}

variable "db_name" {
  type    = string
  default = "franchises"
}

variable "db_username" {
  description = "Database user created outside Terraform, preferably dedicated to the API."
  type        = string
  default     = "franchise_app"
}

variable "db_password_parameter" {
  description = "Name of an existing SSM SecureString parameter (default aws/ssm key). Never supply its value to Terraform."
  type        = string
  default     = "/franchise-api/db-password"
  validation {
    condition     = startswith(var.db_password_parameter, "/")
    error_message = "Use a fully qualified parameter name starting with /."
  }
}

variable "allowed_api_cidr" {
  description = "Public demo by default. Restrict it for private testing. No auth or HTTPS in this demo."
  type        = string
  default     = "0.0.0.0/0"
  validation {
    condition     = can(cidrnetmask(var.allowed_api_cidr))
    error_message = "Provide a valid IPv4 CIDR."
  }
}

variable "desired_count" {
  description = "Use 1 to run the demo or 0 to stop task compute charges."
  type        = number
  default     = 1
  validation {
    condition     = contains([0, 1], var.desired_count)
    error_message = "Use 0 or 1 for this practice deployment."
  }
}
