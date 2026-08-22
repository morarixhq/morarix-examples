# test_data_access.py — Layer 1: talks to the Postgres, Redis, and S3
# clients directly, using the connection info morarix up already wrote to
# .env.morarix. The app's FastAPI routes are never invoked. No mocking, no
# fixture setup beyond what morarix.graph.json declares — run `morarix up`
# first (see README.md).
import json

from app import cache, db, storage


def test_insert_and_list_widgets_round_trips_through_postgres():
    with db.connection() as conn:
        db.ensure_schema(conn)
        with conn.cursor() as cur:
            cur.execute(
                "INSERT INTO widgets (name) VALUES (%s) RETURNING id, name",
                ("gizmo",),
            )
            widget_id, name = cur.fetchone()
    assert name == "gizmo"

    with db.connection() as conn:
        with conn.cursor() as cur:
            cur.execute("SELECT name FROM widgets WHERE id = %s", (widget_id,))
            (fetched_name,) = cur.fetchone()
    assert fetched_name == "gizmo"


def test_cache_set_and_get_round_trips_through_redis():
    client = cache.get_client()
    payload = json.dumps([{"id": 1, "name": "cog"}])

    client.setex("widgets:list:test", 30, payload)
    try:
        assert client.get("widgets:list:test") == payload
    finally:
        client.delete("widgets:list:test")


def test_spec_upload_and_download_round_trips_through_s3():
    client = storage.get_client()
    key = "widgets/test-1/spec.txt"

    client.put_object(Bucket=storage.BUCKET_NAME, Key=key, Body=b"spec contents")
    obj = client.get_object(Bucket=storage.BUCKET_NAME, Key=key)

    assert obj["Body"].read() == b"spec contents"
