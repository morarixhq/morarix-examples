// Demonstrates the point of Morarix: this test uses Node's own built-in
// test runner and knows nothing about Docker or containers. It only reads
// the connection info morarix up already wrote to .env.morarix. Schema and
// seed data (see morarix.graph.json's seed_files) are already in place by
// the time this runs — no CREATE TABLE, no fixture setup, here.
const test = require("node:test");
const assert = require("node:assert/strict");
const { pool } = require("../db");

test.after(async () => {
  await pool.end();
});

test("seed data is already present", async () => {
  const { rows } = await pool.query("SELECT name FROM widgets ORDER BY id");
  assert.deepEqual(
    rows.map((r) => r.name),
    ["sprocket", "gizmo"]
  );
});

test("inserting and listing a widget round-trips through Postgres", async () => {
  const insert = await pool.query(
    "INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
    ["cog"]
  );
  assert.equal(insert.rows[0].name, "cog");

  const { rows } = await pool.query("SELECT id, name FROM widgets WHERE id = $1", [
    insert.rows[0].id,
  ]);
  assert.equal(rows.length, 1);
  assert.equal(rows[0].name, "cog");
});
