variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "project_name" {
  type    = string
  default = "franchise-api"
}

variable "allowed_api_cidr" {
  description = "IPv4 CIDR allowed to access port 8080, preferably your own public IP /32."
  type        = string
  validation {
    condition     = can(cidrnetmask(var.allowed_api_cidr)) && var.allowed_api_cidr != "0.0.0.0/0"
    error_message = "Provide a restricted IPv4 CIDR, not the entire internet."
  }
}

variable "container_image" {
  description = "Full URI of a previously pushed application image, preferably an immutable ECR image digest."
  type        = string
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}
