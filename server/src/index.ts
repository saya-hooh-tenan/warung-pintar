// Server WarungPintar: Better Auth di /api/auth/* dan sinkronisasi toko di /api/store/sync.
import "dotenv/config";
import express from "express";
import cors from "cors";
import { toNodeHandler, fromNodeHeaders } from "better-auth/node";
import { auth } from "./auth.ts";
import { prisma } from "./prisma.ts";
import { emptyPayload, mergePayloads, sanitize } from "./merge.ts";

const app = express();
const origins = (process.env.CORS_ORIGINS ?? "*").split(",");

// CORS: izinkan web membaca header "set-auth-token" (token Bearer dikirim lewat header ini setelah login).
app.use(cors({
  origin: origins.includes("*") ? true : origins,
  credentials: true,
  allowedHeaders: ["Content-Type", "Authorization"],
  exposedHeaders: ["set-auth-token"],
}));

// Better Auth HARUS dipasang sebelum express.json().
app.all("/api/auth/*splat", toNodeHandler(auth));
app.use(express.json({ limit: "10mb" }));

// Cek sesi dari header Authorization: Bearer <token> (atau cookie). Mengembalikan userId atau null.
async function currentUserId(req: express.Request): Promise<string | null> {
  const session = await auth.api.getSession({ headers: fromNodeHeaders(req.headers) });
  return session?.user?.id ?? null;
}

// GET: ambil data toko terbaru milik akun yang login.
app.get("/api/store/sync", async (req, res) => {
  const userId = await currentUserId(req);
  if (!userId) return res.status(401).json({ error: "Belum login" });
  const row = await prisma.warungStoreData.findUnique({ where: { userId } });
  res.json({
    payload: row ? JSON.parse(row.syncPayload) : emptyPayload(),
    revision: row?.revision ?? 0,
    serverTime: Date.now(),
  });
});

// POST: terima data klien -> GABUNGKAN dengan data server (bukan menimpa) -> simpan -> kembalikan hasil gabungan.
app.post("/api/store/sync", async (req, res) => {
  const userId = await currentUserId(req);
  if (!userId) return res.status(401).json({ error: "Belum login" });
  const incoming = sanitize(req.body?.payload);
  const row = await prisma.warungStoreData.findUnique({ where: { userId } });
  const current = row ? JSON.parse(row.syncPayload) : emptyPayload();
  const merged = mergePayloads(current, incoming);
  const text = JSON.stringify(merged);
  const changed = !row || row.syncPayload !== text;
  const saved = changed
    ? await prisma.warungStoreData.upsert({
        where: { userId },
        create: { userId, syncPayload: text, revision: 1 },
        update: { syncPayload: text, revision: { increment: 1 } },
      })
    : row!;
  res.json({ payload: merged, revision: saved.revision, serverTime: Date.now() });
});

app.get("/api/health", (_req, res) => res.json({ ok: true }));

const port = Number(process.env.PORT ?? 3000);
app.listen(port, "0.0.0.0", () => console.log(`WarungPintar server berjalan di http://localhost:${port}`));
