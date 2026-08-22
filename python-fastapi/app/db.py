# db.py — the only module that knows how to reach Postgres.
#
# Connects using MORARIX_DB_CONNECTION_STRING, the env var morarix up
# writes into .env.morarix for the "db" dependency declared in
# morarix.graph.json. See config.py for how that file gets into the
# process environment.
import contextlib
from typing import Iterator

import psycopg

from . import config


def get_connection() -> psycopg.Connection:
    connection_string = config.require_env("MORARIX_DB_CONNECTION_STRING")
    return psycopg.connect(connection_string)


@contextlib.contextmanager
def connection() -> Iterator[psycopg.Connection]:
    """Open a short-lived connection for one request/operation: commit on
    clean exit, roll back (implicitly, via close-without-commit) on
    exception, always close. Good enough for an example service — a real
    app would keep a pool (psycopg_pool) instead of connecting per call."""
    conn = get_connection()
    try:
        yield conn
        conn.commit()
    finally:
        conn.close()


def ensure_schema(conn: psycopg.Connection) -> None:
    """Since this graph declares no seed_files, the app creates its own
    table on startup — exactly the ensureSchema() pattern in
    go-postgres/db.go, just with psycopg instead of database/sql."""
    with conn.cursor() as cur:
        cur.execute(
            """
            CREATE TABLE IF NOT EXISTS widgets (
                id SERIAL PRIMARY KEY,
                name TEXT NOT NULL,
                created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
            """
        )
    conn.commit()
