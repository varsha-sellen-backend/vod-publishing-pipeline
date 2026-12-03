# Read model for GET /catalog/{id}. One item per asset, keyed by assetId.
resource "aws_dynamodb_table" "catalog" {
  name         = "${var.name_prefix}-catalog"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "assetId"

  attribute {
    name = "assetId"
    type = "S"
  }

  point_in_time_recovery {
    enabled = !local.use_localstack
  }
}
