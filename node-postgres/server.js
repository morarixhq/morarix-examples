const http = require("http");
const { pool } = require("./db");

async function handle(req, res) {
  if (req.method === "GET" && req.url === "/health") {
    await pool.query("SELECT 1");
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ status: "ok" }));
    return;
  }

  if (req.method === "GET" && req.url === "/widgets") {
    const { rows } = await pool.query("SELECT id, name FROM widgets ORDER BY id");
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify(rows));
    return;
  }

  if (req.method === "POST" && req.url === "/widgets") {
    let body = "";
    for await (const chunk of req) body += chunk;
    const { name } = JSON.parse(body || "{}");
    if (!name) {
      res.writeHead(400, { "content-type": "application/json" });
      res.end(JSON.stringify({ error: "name is required" }));
      return;
    }
    const { rows } = await pool.query(
      "INSERT INTO widgets (name) VALUES ($1) RETURNING id, name",
      [name]
    );
    res.writeHead(201, { "content-type": "application/json" });
    res.end(JSON.stringify(rows[0]));
    return;
  }

  res.writeHead(404, { "content-type": "application/json" });
  res.end(JSON.stringify({ error: "not found" }));
}

const server = http.createServer((req, res) => {
  handle(req, res).catch((err) => {
    res.writeHead(500, { "content-type": "application/json" });
    res.end(JSON.stringify({ error: err.message }));
  });
});

const port = process.env.PORT || 3000;

if (require.main === module) {
  server.listen(port, () => {
    console.log(`node-postgres example listening on :${port}`);
  });
}

module.exports = { server };
