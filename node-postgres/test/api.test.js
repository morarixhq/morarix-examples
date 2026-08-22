// The complementary layer to widgets.test.js: that file talks to the pg
// pool directly, this one talks to the app's real HTTP routes and DTOs
// (JSON request/response bodies). This is what actually proves the app's
// routing and serialization are wired correctly to the real, seeded
// Postgres dependency morarix up already provisioned — a mocked unit test
// can't catch these bugs, and a DB-layer test skips the HTTP layer
// entirely.
const test = require("node:test");
const assert = require("node:assert/strict");
const { server } = require("../server");
const { pool } = require("../db");

let baseUrl;

test.before(async () => {
  await new Promise((resolve) => server.listen(0, resolve));
  baseUrl = `http://localhost:${server.address().port}`;
});

test.after(async () => {
  await new Promise((resolve) => server.close(resolve));
  await pool.end();
});

test("GET /health reports ok", async () => {
  const res = await fetch(`${baseUrl}/health`);
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { status: "ok" });
});

test("GET /widgets returns the seeded widgets as DTOs", async () => {
  const res = await fetch(`${baseUrl}/widgets`);
  assert.equal(res.status, 200);
  const widgets = await res.json();
  assert.ok(widgets.some((w) => w.name === "sprocket"));
  assert.ok(widgets.some((w) => w.name === "gizmo"));
});

test("POST /widgets creates a widget from a DTO and 400s on an invalid one", async () => {
  const created = await fetch(`${baseUrl}/widgets`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ name: "widget-api" }),
  });
  assert.equal(created.status, 201);
  const dto = await created.json();
  assert.equal(dto.name, "widget-api");
  assert.ok(dto.id);

  const rejected = await fetch(`${baseUrl}/widgets`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({}),
  });
  assert.equal(rejected.status, 400);
});
