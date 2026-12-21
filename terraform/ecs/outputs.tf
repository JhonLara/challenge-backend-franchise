output "ecs_cluster" {
  value = aws_ecs_cluster.api.name
}

output "ecs_service" {
  value = aws_ecs_service.api.name
}

output "image_uri" {
  value = local.image
}

output "rds_endpoint" {
  value = data.aws_db_instance.existing.endpoint
}

output "api_security_group" {
  value = aws_security_group.api.id
}
