output "rds_endpoint" {
  description = "Private MySQL endpoint"
  value       = aws_db_instance.mysql.endpoint
}

output "ecs_cluster" {
  value = aws_ecs_cluster.main.name
}

output "ecs_service" {
  value = aws_ecs_service.api.name
}
