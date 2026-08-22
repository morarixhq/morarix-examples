// src/app.ts — the Express app itself, factored out of src/server.ts so
// tests can exercise it directly with supertest (no network listener, no
// ensureSchema() call baked in — tests call that themselves, same as
// go-postgres's api_test.go does for openDB()/ensureSchema()).
import express, { type Express, type Request, type Response } from "express";
import { GetObjectCommand, PutObjectCommand } from "@aws-sdk/client-s3";
import { ASSETS_BUCKET, pool, redis, s3, type Widget } from "./db";

const CACHE_KEY = "widgets:list";
const CACHE_TTL_SECONDS = 30;

function specKey(id: number | string): string {
  return `widgets/${id}/spec.txt`;
}

function isNotFound(err: unknown): boolean {
  const e = err as { name?: string; $metadata?: { httpStatusCode?: number } };
  return e?.name === "NoSuchKey" || e?.$metadata?.httpStatusCode === 404;
}

export function createApp(): Express {
  const app = express();
  app.use(express.json());
  // PUT /widgets/:id/spec takes a raw text body, not JSON.
  app.use(express.text({ type: "text/plain" }));

  app.get("/health", async (_req: Request, res: Response) => {
    await pool.query("SELECT 1");
    res.json({ status: "ok" });
  });

  // Cache-aside: serve morarix's cached JSON verbatim on a hit; on a miss,
  // query Postgres, cache the serialized result for 30s, then return it.
  app.get("/widgets", async (_req: Request, res: Response) => {
    const cached = await redis.get(CACHE_KEY);
    if (cached !== null) {
      res.type("application/json").send(cached);
      return;
    }

    const { rows } = await pool.query<Widget>("SELECT id, name FROM widgets ORDER BY id");
    const body = JSON.stringify(rows);
    await redis.setex(CACHE_KEY, CACHE_TTL_SECONDS, body);
    res.type("application/json").send(body);
  });

  app.post("/widgets", async (req: Request, res: Response) => {
    const name = typeof req.body?.name === "string" ? req.body.name : undefined;
    if (!name) {
      res.status(400).json({ error: "name is required" });
      return;
    }

    const { rows } = await pool.query<Widget>(
      "INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
      [name]
    );
    // Invalidate the cached list so GET /widgets doesn't serve stale data.
    await redis.del(CACHE_KEY);
    res.status(201).json(rows[0]);
  });

  app.put("/widgets/:id/spec", async (req: Request, res: Response) => {
    const { id } = req.params;
    const { rows } = await pool.query<Widget>("SELECT id FROM widgets WHERE id = $1", [id]);
    if (rows.length === 0) {
      res.status(404).json({ error: "widget not found" });
      return;
    }

    const body = typeof req.body === "string" ? req.body : "";
    await s3.send(
      new PutObjectCommand({
        Bucket: ASSETS_BUCKET,
        Key: specKey(id),
        Body: body,
        ContentType: "text/plain",
      })
    );
    res.sendStatus(200);
  });

  app.get("/widgets/:id/spec", async (req: Request, res: Response) => {
    const { id } = req.params;
    const { rows } = await pool.query<Widget>("SELECT id FROM widgets WHERE id = $1", [id]);
    if (rows.length === 0) {
      res.status(404).json({ error: "widget not found" });
      return;
    }

    try {
      const object = await s3.send(
        new GetObjectCommand({ Bucket: ASSETS_BUCKET, Key: specKey(id) })
      );
      const text = (await object.Body?.transformToString()) ?? "";
      res.type("text/plain").send(text);
    } catch (err) {
      if (isNotFound(err)) {
        res.status(404).json({ error: "spec not found" });
        return;
      }
      throw err;
    }
  });

  return app;
}
