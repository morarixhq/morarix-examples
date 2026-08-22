# storage.py — the only module that knows how to reach S3 (LocalStack).
#
# Unlike db.py/cache.py, the "assets" dependency is type `s3`, which has no
# MORARIX_ASSETS_CONNECTION_STRING at all — only host/port exist for s3, no
# connection_string, no credentials. The app builds its own endpoint URL
# from MORARIX_ASSETS_HOST/MORARIX_ASSETS_PORT and authenticates with
# LocalStack's conventional dummy static credentials. The "widget-assets"
# bucket itself is created by Morarix's own provisioning (the `resource`
# block in morarix.graph.json) before the app ever runs — this module never
# creates it.
import boto3
from botocore.client import Config

from . import config

BUCKET_NAME = "widget-assets"


def get_client():
    host = config.require_env("MORARIX_ASSETS_HOST")
    port = config.require_env("MORARIX_ASSETS_PORT")
    return boto3.client(
        "s3",
        endpoint_url=f"http://{host}:{port}",
        region_name="us-east-1",
        aws_access_key_id="test",
        aws_secret_access_key="test",
        config=Config(s3={"addressing_style": "path"}),
    )
