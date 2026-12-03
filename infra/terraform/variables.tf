variable "region" {
  description = "AWS region"
  type        = string
  default     = "eu-west-1"
}

variable "name_prefix" {
  description = "Prefix for every resource name"
  type        = string
  default     = "vod"
}

variable "max_receive_count" {
  description = "Attempts before SQS moves a message to the dead-letter queue"
  type        = number
  default     = 3
}

variable "visibility_timeout_seconds" {
  description = "How long a received message stays hidden while a worker handles it"
  type        = number
  default     = 60
}

variable "localstack_endpoint" {
  description = "Set to http://localhost:4566 to apply against LocalStack; leave empty for real AWS"
  type        = string
  default     = ""
}
