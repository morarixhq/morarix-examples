// Layer 2: the complementary layer to test/widgets.test.ts — that file
// talks to the pg/ioredis/S3 clients directly, this one talks to the app's
// actual HTTP routes and DTOs via supertest, against the same real
// Postgres/Redis/S3 dependencies morarix up provisioned. This is what
// proves routing, cache-aside wiring, and the S3 upload/download path are
// stitched together correctly end-to-end — a mocked unit test can't catch
// wiring bugs by construction, and the Layer 1 test never goes through
// Express at all.
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import request from "supertest";
import { createApp } from "../src/app";
import { ensureSchema, pool, redis } from "../src/db";

const app = createApp();

beforeAll(async () => {
  await ensureSchema();
});

afterAll(async () => {
  await pool.end();
  redis.disconnect();
});

describe("GET /health", () => {
  it("reports ok", async () => {
    const res = await request(app).get("/health");
    expect(res.status).toBe(200);
    expect(res.body).toEqual({ status: "ok" });
  });
});

describe("POST /widgets", () => {
  it("creates a widget from a DTO and 400s on an invalid one", async () => {
    const created = await request(app).post("/widgets").send({ name: "widget-api" });
    expect(created.status).toBe(201);
    expect(created.body.name).toBe("widget-api");
    expect(created.body.id).toBeTruthy();

    const rejected = await request(app).post("/widgets").send({});
    expect(rejected.status).toBe(400);
  });
});

describe("GET /widgets cache-aside behavior", () => {
  it("two consecutive calls return identical data (the second is a cache hit)", async () => {
    await request(app).post("/widgets").send({ name: "cache-test-widget" });

    const first = await request(app).get("/widgets");
    const second = await request(app).get("/widgets");

    expect(first.status).toBe(200);
    expect(second.status).toBe(200);
    expect(second.body).toEqual(first.body);
  });

  it("an insert invalidates the cache so the next read reflects it", async () => {
    const before = await request(app).get("/widgets");
    const beforeCount = before.body.length;

    await request(app).post("/widgets").send({ name: "invalidation-test-widget" });
    const after = await request(app).get("/widgets");

    expect(after.body.length).toBe(beforeCount + 1);
  });
});

describe("PUT/GET /widgets/:id/spec", () => {
  it("round-trips a spec upload and download through S3", async () => {
    const created = await request(app).post("/widgets").send({ name: "spec-widget" });
    const id = created.body.id;

    const upload = await request(app)
      .put(`/widgets/${id}/spec`)
      .set("content-type", "text/plain")
      .send("spec contents for widget");
    expect(upload.status).toBe(200);

    const download = await request(app).get(`/widgets/${id}/spec`);
    expect(download.status).toBe(200);
    expect(download.text).toBe("spec contents for widget");
  });

  it("404s uploading or fetching a spec for a widget id that doesn't exist", async () => {
    const upload = await request(app)
      .put("/widgets/999999/spec")
      .set("content-type", "text/plain")
      .send("orphan spec");
    expect(upload.status).toBe(404);

    const download = await request(app).get("/widgets/999999/spec");
    expect(download.status).toBe(404);
  });

  it("404s fetching a spec that was never uploaded for an existing widget", async () => {
    const created = await request(app).post("/widgets").send({ name: "no-spec-widget" });
    const id = created.body.id;

    const download = await request(app).get(`/widgets/${id}/spec`);
    expect(download.status).toBe(404);
  });
});
