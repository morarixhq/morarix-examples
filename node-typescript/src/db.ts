// src/db.ts — the only module that knows how to reach Postgres, Redis, and
// S3. Everything else (src/app.ts, the tests) imports its clients from
// here, never constructs its own.
//
// Connection info comes from .env.morarix, the file `morarix up` writes.
// It is never committed and never hand-edited — see morarix.graph.json for
// the three dependencies it's generated from. `dotenv.config` resolves
// ".env.morarix" against the current working directory, so run every
// command (morarix up, npm start, npm test) from this directory, same as
// the other reference examples.
//
// This graph declares no seed_files for "db", so — like go-postgres, and
// unlike node-postgres — ensureSchema() below still creates the widgets
// table itself on startup.
import dotenv from "dotenv";
import { Pool, type QueryResultRow } from "pg";
import Redis from "ioredis";
import { S3Client } from "@aws-sdk/client-s3";

dotenv.config({ path: ".env.morarix" });

function requireEnv(name: string): string {
  const value = process.env[name];
  if (!value) {
    throw new Error(`${name} is not set — run \`morarix up\` first (see README.md)`);
  }
  return value;
}

export const pool = new Pool({
  connectionString: requireEnv("MORARIX_DB_CONNECTION_STRING"),
});

export const redis = new Redis(requireEnv("MORARIX_CACHE_CONNECTION_STRING"));

// S3 (LocalStack) has no connection_string and no credentials of its own —
// only host/port are ever written for an s3 dependency. The endpoint is
// built by hand, and LocalStack's conventional dummy static credentials
// are used since there's nothing real to authenticate.
export const s3 = new S3Client({
  endpoint: `http://${requireEnv("MORARIX_ASSETS_HOST")}:${requireEnv("MORARIX_ASSETS_PORT")}`,
  region: "us-east-1",
  credentials: { accessKeyId: "test", secretAccessKey: "test" },
  forcePathStyle: true,
});

// Matches the "assets" dependency's resource.bucket_name in
// morarix.graph.json — morarix up creates this bucket automatically.
export const ASSETS_BUCKET = "widget-assets";

export interface Widget extends QueryResultRow {
  id: number;
  name: string;
}

export async function ensureSchema(): Promise<void> {
  await pool.query(`
    CREATE TABLE IF NOT EXISTS widgets (
      id SERIAL PRIMARY KEY,
      name TEXT NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT now()
    )
  `);
}
