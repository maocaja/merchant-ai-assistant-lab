import json
import logging
import os
import urllib.error
import urllib.request

import boto3

logger = logging.getLogger()
logger.setLevel(logging.INFO)

SECRET_NAME = os.environ.get("APP_CONFIG_SECRET_NAME", "")
REGION = os.environ.get("AWS_REGION", "us-east-1")


def handler(event, context):
    if not _has_markdown_event(event):
        logger.info("No markdown objects in event, skipping reload")
        return {"status": "skipped", "reason": "no-markdown-objects"}

    config = _load_config()
    base_url = config.get("AGENT_BASE_URL", "").rstrip("/")
    token = config.get("MERCHANT_INTERNAL_TOKEN", "")

    if not base_url or not token:
        raise RuntimeError("AGENT_BASE_URL and MERCHANT_INTERNAL_TOKEN must be set in app config secret")

    request = urllib.request.Request(
        f"{base_url}/internal/rag/reload",
        method="POST",
        headers={
            "X-Internal-Token": token,
            "Content-Type": "application/json",
        },
        data=b"{}",
    )

    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            body = response.read().decode("utf-8")
            logger.info("RAG reload succeeded status=%s body=%s", response.status, body)
            return json.loads(body) if body else {"status": "ok"}
    except urllib.error.HTTPError as ex:
        error_body = ex.read().decode("utf-8", errors="replace")
        logger.error("RAG reload failed status=%s body=%s", ex.code, error_body)
        raise RuntimeError(f"RAG reload failed with HTTP {ex.code}: {error_body}") from ex


def _has_markdown_event(event):
    for record in event.get("Records", []):
        key = record.get("s3", {}).get("object", {}).get("key", "")
        if key.endswith(".md"):
            return True
    return False


def _load_config():
    if not SECRET_NAME:
        raise RuntimeError("APP_CONFIG_SECRET_NAME environment variable is required")

    client = boto3.client("secretsmanager", region_name=REGION)
    response = client.get_secret_value(SecretId=SECRET_NAME)
    return json.loads(response["SecretString"])
