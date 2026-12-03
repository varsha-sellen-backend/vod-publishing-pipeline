# Processing: POST /assets -> processing queue -> worker. Failed messages go to the DLQ.

resource "aws_sqs_queue" "processing_dlq" {
  name                      = "${var.name_prefix}-processing-dlq"
  message_retention_seconds = 1209600 # 14 days, time to investigate
}

resource "aws_sqs_queue" "processing" {
  name                       = "${var.name_prefix}-processing"
  visibility_timeout_seconds = var.visibility_timeout_seconds
  receive_wait_time_seconds  = 10

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.processing_dlq.arn
    maxReceiveCount     = var.max_receive_count
  })
}

# Publishing: worker -> SNS topic -> catalog queue -> catalog consumer -> DynamoDB.

resource "aws_sns_topic" "asset_published" {
  name = "${var.name_prefix}-asset-published"
}

resource "aws_sqs_queue" "catalog_dlq" {
  name                      = "${var.name_prefix}-catalog-dlq"
  message_retention_seconds = 1209600
}

resource "aws_sqs_queue" "catalog" {
  name                       = "${var.name_prefix}-catalog"
  visibility_timeout_seconds = var.visibility_timeout_seconds
  receive_wait_time_seconds  = 10

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.catalog_dlq.arn
    maxReceiveCount     = var.max_receive_count
  })
}

# Raw delivery: the queue receives the event JSON, not the SNS envelope.
resource "aws_sns_topic_subscription" "catalog" {
  topic_arn            = aws_sns_topic.asset_published.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.catalog.arn
  raw_message_delivery = true
}

# Only this topic may send to the catalog queue.
data "aws_iam_policy_document" "catalog_queue" {
  statement {
    effect    = "Allow"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.catalog.arn]

    principals {
      type        = "Service"
      identifiers = ["sns.amazonaws.com"]
    }

    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_sns_topic.asset_published.arn]
    }
  }
}

resource "aws_sqs_queue_policy" "catalog" {
  queue_url = aws_sqs_queue.catalog.id
  policy    = data.aws_iam_policy_document.catalog_queue.json
}
