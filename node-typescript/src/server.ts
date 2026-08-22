// src/server.ts — the process entry point. Creates the widgets table if it
// doesn't exist yet (see db.ts's ensureSchema — this graph declares no
// seed_files), then starts listening. Kept separate from src/app.ts so
// tests can import createApp() without also starting a network listener.
import { createApp } from "./app";
import { ensureSchema } from "./db";

const PORT = Number(process.env.PORT) || 3000;

async function main(): Promise<void> {
  await ensureSchema();
  const app = createApp();
  app.listen(PORT, () => {
    console.log(`node-typescript example listening on :${PORT}`);
  });
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
