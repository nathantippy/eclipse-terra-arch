variable "target" {
  type = string
}

variable "other" {
  type = string
}

locals {
  level1 = "${var.target}-one"
  level2 = "${local.level1}-two"
  level3 = "${local.level2}-three"
  decoy1 = "${var.other}-a"
  decoy2 = "${local.decoy1}-b"
}

resource "aws_s3_bucket" "deep" {
  bucket = local.level3
}

resource "aws_s3_bucket" "direct" {
  bucket = var.target
}

resource "aws_s3_bucket" "unrelated" {
  bucket = local.decoy2
}

module "network" {
  source = "./net"
  name   = aws_s3_bucket.deep.id
}

output "summary" {
  value = module.network
}

output "direct_out" {
  value = aws_s3_bucket.direct.id
}

output "unrelated_out" {
  value = aws_s3_bucket.unrelated.id
}
