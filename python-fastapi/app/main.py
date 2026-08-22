# main.py — the FastAPI app. Wires together db.py, cache.py, and
# storage.py; nothing here is Morarix-aware beyond reading the connection
# info those modules already resolve from .env.morarix (see config.py).
#
# Note the import-time contract: importing this module (or any of
# db.py/cache.py/storage.py) never opens a real connection — connections
# are only made lazily, inside request handlers and the startup hook
# below. That keeps `import app.main` safe without live Postgres/Redis/S3
# behind it, which is what lets this module be imported for a syntax/import
# smoke check without a running `morarix up`.
import json
from contextlib import asynccontextmanager
from typing import AsyncIterator

import psycopg
from botocore.exceptions import ClientError
from fastapi import FastAPI, HTTPException, Request, Response

from . import cache, db, storage

CACHE_KEY = "widgets:list"
CACHE_TTL_SECONDS = 30


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    with db.connection() as conn:
        db.ensure_schema(conn)
    yield


app = FastAPI(title="python-fastapi morarix example", lifespan=lifespan)


def _widget_exists(conn: psycopg.Connection, widget_id: int) -> bool:
    with conn.cursor() as cur:
        cur.execute("SELECT 1 FROM widgets WHERE id = %s", (widget_id,))
        return cur.fetchone() is not None


@app.get("/health")
def health():
    with db.connection() as conn:
        with conn.cursor() as cur:
            cur.execute("SELECT 1")
    cache.get_client().ping()
    return {"status": "ok"}


@app.post("/widgets", status_code=201)
def create_widget(body: dict):
    name = body.get("name")
    if not name:
        raise HTTPException(status_code=400, detail="name is required")

    with db.connection() as conn:
        with conn.cursor() as cur:
            cur.execute(
                "INSERT INTO widgets (name) VALUES (%s) RETURNING id, name",
                (name,),
            )
            widget_id, widget_name = cur.fetchone()

    # Invalidate the cached list so GET /widgets doesn't keep serving a
    # stale snapshot from before this insert.
    cache.get_client().delete(CACHE_KEY)

    return {"id": widget_id, "name": widget_name}


@app.get("/widgets")
def list_widgets():
    redis_client = cache.get_client()

    cached = redis_client.get(CACHE_KEY)
    if cached is not None:
        return Response(content=cached, media_type="application/json")

    with db.connection() as conn:
        with conn.cursor() as cur:
            cur.execute("SELECT id, name FROM widgets ORDER BY id")
            widgets = [{"id": row[0], "name": row[1]} for row in cur.fetchall()]

    body = json.dumps(widgets)
    redis_client.setex(CACHE_KEY, CACHE_TTL_SECONDS, body)
    return Response(content=body, media_type="application/json")


@app.put("/widgets/{widget_id}/spec")
async def upload_spec(widget_id: int, request: Request):
    body = await request.body()

    with db.connection() as conn:
        if not _widget_exists(conn, widget_id):
            raise HTTPException(status_code=404, detail="widget not found")

    storage.get_client().put_object(
        Bucket=storage.BUCKET_NAME,
        Key=f"widgets/{widget_id}/spec.txt",
        Body=body,
    )
    return Response(status_code=200)


@app.get("/widgets/{widget_id}/spec")
def download_spec(widget_id: int):
    with db.connection() as conn:
        if not _widget_exists(conn, widget_id):
            raise HTTPException(status_code=404, detail="widget not found")

    try:
        obj = storage.get_client().get_object(
            Bucket=storage.BUCKET_NAME,
            Key=f"widgets/{widget_id}/spec.txt",
        )
    except ClientError as exc:
        code = exc.response.get("Error", {}).get("Code")
        if code in ("NoSuchKey", "404"):
            raise HTTPException(status_code=404, detail="spec not found") from exc
        raise

    return Response(content=obj["Body"].read(), media_type="text/plain")
