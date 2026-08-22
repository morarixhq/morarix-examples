// db.js — the only file that knows how to reach Postgres. Everything else
// (server.js, tests) goes through this module.
//
// Connection info comes from .env.morarix, the file `morarix up` writes.
// It is never committed and never hand-edited — see morarix.graph.json for
// the declared dependency this is generated from. Schema and seed data are
// declared there too (seed_files) and applied by `morarix up` itself, so
// there is no ensureSchema()/CREATE TABLE step here at all.
require("dotenv").config({ path: require("path").join(__dirname, ".env.morarix") });

const { Pool } = require("pg");

const connectionString = process.env.MORARIX_DB_CONNECTION_STRING;
if (!connectionString) {
  throw new Error(
    "MORARIX_DB_CONNECTION_STRING is not set — run `morarix up` first (see README.md)"
  );
}

const pool = new Pool({ connectionString });

module.exports = { pool };
