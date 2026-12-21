variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "project_name" {
  type    = string
  default = "franchise-api"
}

variable "allowed_api_cidr" {
  description = "IPv4 CIDR for HTTP port 8080. Prefer a restricted /32; public access requires explicit opt-in."
  type        = string
  validation {
    condition     = can(cidrnetmask(var.allowed_api_cidr))
    error_message = "Provide a valid IPv4 CIDR."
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

variable "allow_public_demo_api" {
  description = "Explicit opt-in to public HTTP access for fictional test data only."
  type        = bool
  default     = false
}

variable "db_engine_version" {
  description = "MySQL version family for the private RDS instance."
  type        = string
  default     = "8.4"
}
