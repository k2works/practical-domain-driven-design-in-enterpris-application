# 外部原本の payload と必要書類の S3（ADR-008。RET-03・PV-01）。
# バージョニングと Object Lock を有効にし、暗号化し、公開を遮断する。
# Object Lock の保持期間は未決（非機能要件 RET-03）のため、変数 retention_days に既定値を置かない。

resource "aws_s3_bucket" "this" {
  bucket              = var.bucket_name
  object_lock_enabled = true
}

resource "aws_s3_bucket_versioning" "this" {
  bucket = aws_s3_bucket.this.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "this" {
  bucket = aws_s3_bucket.this.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "aws:kms"
    }
    bucket_key_enabled = true
  }
}

resource "aws_s3_bucket_public_access_block" "this" {
  bucket                  = aws_s3_bucket.this.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_object_lock_configuration" "this" {
  bucket = aws_s3_bucket.this.id

  rule {
    default_retention {
      mode = var.retention_mode
      days = var.retention_days
    }
  }

  depends_on = [aws_s3_bucket_versioning.this]
}

# TLS 以外の接続を拒否する
data "aws_iam_policy_document" "tls_only" {
  statement {
    sid       = "DenyInsecureTransport"
    effect    = "Deny"
    actions   = ["s3:*"]
    resources = [aws_s3_bucket.this.arn, "${aws_s3_bucket.this.arn}/*"]

    principals {
      type        = "*"
      identifiers = ["*"]
    }

    condition {
      test     = "Bool"
      variable = "aws:SecureTransport"
      values   = ["false"]
    }
  }

  # 必要書類のウイルス検査（ADR-022）。GuardDuty の検査の結果のタグが NO_THREATS_FOUND でないオブジェクトは、
  # 検査のロール以外が読めないようにする（アプリの制御と合わせた多重の防御）。タグのないオブジェクトも拒否になる
  dynamic "statement" {
    for_each = var.malware_scan_role_arn == null ? [] : [1]

    content {
      sid       = "DenyReadUnlessScanned"
      effect    = "Deny"
      actions   = ["s3:GetObject", "s3:GetObjectVersion"]
      resources = ["${aws_s3_bucket.this.arn}/*"]

      principals {
        type        = "*"
        identifiers = ["*"]
      }

      condition {
        test     = "StringNotEquals"
        variable = "s3:ExistingObjectTag/GuardDutyMalwareScanStatus"
        values   = ["NO_THREATS_FOUND"]
      }

      condition {
        test     = "StringNotEquals"
        variable = "aws:PrincipalArn"
        values   = [var.malware_scan_role_arn]
      }
    }
  }
}

resource "aws_s3_bucket_policy" "tls_only" {
  bucket = aws_s3_bucket.this.id
  policy = data.aws_iam_policy_document.tls_only.json

  depends_on = [aws_s3_bucket_public_access_block.this]
}

variable "bucket_name" {
  description = "バケット名（アカウントとリージョンで一意にする）"
  type        = string
}

variable "retention_mode" {
  description = "Object Lock のモード（GOVERNANCE か COMPLIANCE）。未決（RET-03）のため既定値を置かない"
  type        = string

  validation {
    condition     = contains(["GOVERNANCE", "COMPLIANCE"], var.retention_mode)
    error_message = "GOVERNANCE か COMPLIANCE を指定する。"
  }
}

variable "malware_scan_role_arn" {
  description = "GuardDuty のマルウェア保護が引き受けるロールの ARN。指定すると、検査の結果のタグが NO_THREATS_FOUND でないオブジェクトの読み取りを、このロール以外に対して拒否する（ADR-022）。null なら拒否しない（外部原本のバケット）"
  type        = string
  default     = null
}

variable "retention_days" {
  description = "Object Lock の保持日数。未決（RET-03）のため既定値を置かない"
  type        = number
}

output "bucket_arn" {
  value = aws_s3_bucket.this.arn
}

output "bucket_id" {
  value = aws_s3_bucket.this.id
}
