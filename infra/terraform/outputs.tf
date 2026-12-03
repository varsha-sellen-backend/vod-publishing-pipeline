output "processing_queue_url" {
  value = aws_sqs_queue.processing.url
}

output "processing_dlq_url" {
  value = aws_sqs_queue.processing_dlq.url
}

output "catalog_queue_url" {
  value = aws_sqs_queue.catalog.url
}

output "asset_published_topic_arn" {
  value = aws_sns_topic.asset_published.arn
}

output "catalog_table_name" {
  value = aws_dynamodb_table.catalog.name
}
