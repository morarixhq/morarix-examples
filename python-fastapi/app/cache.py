# cache.py — the only module that knows how to reach Redis.
#
# Connects using MORARIX_CACHE_CONNECTION_STRING, the env var morarix up
# writes into .env.morarix for the "cache" dependency declared in
# morarix.graph.json. Used for cache-aside reads of the widget list — see
# app/main.py's list_widgets().
import redis

from . import config


def get_client() -> redis.Redis:
    connection_string = config.require_env("MORARIX_CACHE_CONNECTION_STRING")
    # redis-py doesn't open a socket until the first command, so building a
    # client here doesn't touch the network — same lazy-connect story as
    # get_connection() below, just without a call to make.
    return redis.Redis.from_url(connection_string, decode_responses=True)
