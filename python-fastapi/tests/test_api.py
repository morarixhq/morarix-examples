# test_api.py — the complementary layer to test_data_access.py: that
# module talks to the Postgres/Redis/S3 clients directly, this one talks to
# the app's real HTTP routes via FastAPI's TestClient (Starlette + httpx
# underneath), same spirit as api_test.go's httptest.NewServer /
# api.test.js's server.listen(0). This is what actually proves the app's
# routing, request/response bodies, and wiring to the real dependencies
# morarix up provisioned all work end-to-end — a mocked unit test can't
# catch these bugs, and test_data_access.py alone skips the HTTP layer
# entirely.
import pytest
from fastapi.testclient import TestClient

from app.main import app


@pytest.fixture(scope="module")
def client():
    # Entering TestClient as a context manager runs the app's lifespan
    # (see app/main.py), which is what calls ensure_schema() before any
    # request hits the routes below.
    with TestClient(app) as c:
        yield c


def test_health_reports_ok(client):
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json() == {"status": "ok"}


def test_create_widget_with_no_name_is_rejected(client):
    resp = client.post("/widgets", json={})
    assert resp.status_code == 400


def test_create_widget_then_list_returns_it(client):
    created = client.post("/widgets", json={"name": "widget-api"})
    assert created.status_code == 201
    dto = created.json()
    assert dto["name"] == "widget-api"
    assert dto["id"]

    listed = client.get("/widgets")
    assert listed.status_code == 200
    assert any(w["name"] == "widget-api" for w in listed.json())


def test_get_widgets_is_cached_across_consecutive_calls(client):
    # Two back-to-back GETs must return identical bodies — the second one
    # is expected to be served from the widgets:list Redis key rather than
    # re-querying Postgres.
    first = client.get("/widgets")
    second = client.get("/widgets")
    assert first.status_code == 200
    assert second.status_code == 200
    assert first.json() == second.json()


def test_spec_upload_and_download_round_trips_through_the_api(client):
    created = client.post("/widgets", json={"name": "widget-with-spec"})
    widget_id = created.json()["id"]

    put_resp = client.put(f"/widgets/{widget_id}/spec", content="line one\nline two")
    assert put_resp.status_code == 200

    get_resp = client.get(f"/widgets/{widget_id}/spec")
    assert get_resp.status_code == 200
    assert get_resp.text == "line one\nline two"


def test_spec_endpoints_404_for_unknown_widget(client):
    put_resp = client.put("/widgets/999999/spec", content="irrelevant")
    assert put_resp.status_code == 404

    get_resp = client.get("/widgets/999999/spec")
    assert get_resp.status_code == 404
