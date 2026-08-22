# config.py — the Morarix-unaware bridge. Loads .env.morarix (the file
# `morarix up` writes) into the process environment before anything else
# reads os.environ. This is the same role env.go plays in go-postgres and
# dotenv.config() plays in node-postgres — just using Python's
# ecosystem-standard python-dotenv instead of hand-rolling a parser.
import os
from pathlib import Path

from dotenv import load_dotenv

_ENV_PATH = Path(__file__).resolve().parent.parent / ".env.morarix"

# override=False (the default): if the shell environment already has these
# vars set (e.g. an engineer's own tooling loaded them), don't clobber that.
load_dotenv(_ENV_PATH)


def require_env(name: str) -> str:
    """Fetch a required env var, or fail with a message pointing at the
    fix — mirrors the error go-postgres/env.go and node-postgres/db.js
    raise when .env.morarix hasn't been written yet."""
    value = os.environ.get(name)
    if not value:
        raise RuntimeError(
            f"{name} is not set — run `morarix up` first (see README.md)"
        )
    return value
