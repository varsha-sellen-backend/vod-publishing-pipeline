locals {
  use_localstack = var.localstack_endpoint != ""
}

provider "aws" {
  region = var.region

  # LocalStack accepts any credentials; real AWS uses the normal credential chain.
  access_key                  = local.use_localstack ? "test" : null
  secret_key                  = local.use_localstack ? "test" : null
  skip_credentials_validation = local.use_localstack
  skip_metadata_api_check     = local.use_localstack
  skip_requesting_account_id  = local.use_localstack

  dynamic "endpoints" {
    for_each = local.use_localstack ? [1] : []
    content {
      sqs      = var.localstack_endpoint
      sns      = var.localstack_endpoint
      dynamodb = var.localstack_endpoint
      sts      = var.localstack_endpoint
    }
  }

  default_tags {
    tags = {
      project = "vod-publishing-pipeline"
    }
  }
}
