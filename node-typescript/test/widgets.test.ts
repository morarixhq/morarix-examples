// Layer 1: talks to the pg pool, the ioredis client, and the S3 client
// directly — no Express app, no HTTP layer at all. Proves the dependencies
// are reachable and that data-access logic (insert+list widgets, a
// Redis SETEX/GET round-trip, an S3 put/get round-trip) is correct. See
// test/api.test.ts for the complementary HTTP-layer proof this doesn't
// cover.
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { GetObjectCommand, PutObjectCommand } from "@aws-sdk/client-s3";
import { ASSETS_BUCKET, ensureSchema, pool, redis, s3 } from "../src/db";

beforeAll(async () => {
  await ensureSchema();
});

afterAll(async () => {
  await pool.end();
  redis.disconnect();
});

describe("postgres: widgets table", () => {
  it("inserting and listing a widget round-trips through Postgres", async () => {
    const insert = await pool.query(
      "INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
      ["cog"]
    );
    expect(insert.rows[0].name).toBe("cog");

    const { rows } = await pool.query("SELECT id, name FROM widgets WHERE id = $1", [
      insert.rows[0].id,
    ]);
    expect(rows).toHaveLength(1);
    expect(rows[0].name).toBe("cog");
  });
});

describe("redis: cache-aside primitives", () => {
  it("a SETEX'd value reads back identically before it expires", async () => {
    const key = "widgets:list:test";
    const value = JSON.stringify([{ id: 1, name: "sprocket" }]);

    await redis.setex(key, 30, value);
    const cached = await redis.get(key);

    expect(cached).toBe(value);
  });
});

describe("s3: spec object storage", () => {
  it("a put object round-trips through get, byte for byte", async () => {
    const key = "widgets/test-widget/spec.txt";
    const body = "test spec contents";

    await s3.send(
      new PutObjectCommand({
        Bucket: ASSETS_BUCKET,
        Key: key,
        Body: body,
        ContentType: "text/plain",
      })
    );

    const object = await s3.send(new GetObjectCommand({ Bucket: ASSETS_BUCKET, Key: key }));
    const text = await object.Body?.transformToString();

    expect(text).toBe(body);
  });
});
