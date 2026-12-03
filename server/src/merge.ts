// Penggabungan data per-record (TIDAK menimpa seluruh data):
//   produk    -> kunci id, pemenang = updatedAt terbaru (hapus = tombstone `deleted`)
//   log stok  -> gabungan (union) berdasarkan id
//   transaksi -> gabungan (union) berdasarkan id (= notaId + "|" + kunci produk)
// Stok TIDAK disimpan langsung, tetapi dihitung: baseStock + jumlah delta log setelah baseAt.
// Logika yang sama ditulis ulang di web/js/dataStore.js dan app/.../SyncManager.java.

export type Product = {
  id: string; name: string; category: string; emoji: string; sku: number;
  cost: number; sell: number; baseStock: number; baseAt: number; updatedAt: number; deleted?: boolean;
};
export type Movement = { id: string; ts: number; time: string; pid: string; name: string; type: string; qty: number; delta: number; note: string };
export type TrxLine = {
  id: string; notaId: string; trxNo: number; ts: number; time: string; day: number; month: number;
  pid: string; name: string; qty: number; revenue: number; profit: number; method: string; paid: number;
};
export type Payload = { v: number; products: Product[]; movements: Movement[]; transactions: TrxLine[]; counters: { nextSku: number } };

export function emptyPayload(): Payload {
  return { v: 2, products: [], movements: [], transactions: [], counters: { nextSku: 1001 } };
}

// Menggabungkan dua payload. Hasil selalu berurutan tetap supaya dua perangkat menghasilkan isi yang sama.
export function mergePayloads(a: Payload, b: Payload): Payload {
  const products = new Map<string, Product>();
  for (const p of [...(a.products ?? []), ...(b.products ?? [])]) {
    const old = products.get(p.id);
    if (!old || p.updatedAt > old.updatedAt || (p.updatedAt === old.updatedAt && p.deleted && !old.deleted)) products.set(p.id, p);
  }
  const movements = new Map<string, Movement>();
  for (const m of [...(a.movements ?? []), ...(b.movements ?? [])]) if (!movements.has(m.id)) movements.set(m.id, m);
  const trx = new Map<string, TrxLine>();
  for (const t of [...(a.transactions ?? []), ...(b.transactions ?? [])]) if (!trx.has(t.id)) trx.set(t.id, t);
  const byId = (x: { id: string }, y: { id: string }) => (x.id < y.id ? -1 : x.id > y.id ? 1 : 0);
  return {
    v: 2,
    products: [...products.values()].sort(byId),
    movements: [...movements.values()].sort((x, y) => x.ts - y.ts || byId(x, y)),
    transactions: [...trx.values()].sort((x, y) => x.ts - y.ts || byId(x, y)),
    counters: { nextSku: Math.max(a.counters?.nextSku ?? 1001, b.counters?.nextSku ?? 1001) },
  };
}

// Stok sebuah produk = baseStock + total delta log yang terjadi SETELAH baseAt.
export function computeStock(p: Product, movements: Movement[]): number {
  let s = p.baseStock;
  for (const m of movements) if (m.pid === p.id && m.ts > p.baseAt) s += m.delta;
  return s;
}

// Pembersihan masukan dari klien: pastikan bentuk data benar sebelum digabung.
export function sanitize(input: any): Payload {
  const out = emptyPayload();
  if (!input || typeof input !== "object") return out;
  const num = (x: any) => (typeof x === "number" && isFinite(x) ? x : 0);
  const str = (x: any) => (typeof x === "string" ? x.slice(0, 200) : "");
  for (const p of Array.isArray(input.products) ? input.products : [])
    if (p && typeof p.id === "string") out.products.push({ id: str(p.id), name: str(p.name), category: str(p.category), emoji: str(p.emoji), sku: num(p.sku), cost: num(p.cost), sell: num(p.sell), baseStock: num(p.baseStock), baseAt: num(p.baseAt), updatedAt: num(p.updatedAt), deleted: !!p.deleted });
  for (const m of Array.isArray(input.movements) ? input.movements : [])
    if (m && typeof m.id === "string") out.movements.push({ id: str(m.id), ts: num(m.ts), time: str(m.time), pid: str(m.pid), name: str(m.name), type: str(m.type), qty: num(m.qty), delta: num(m.delta), note: str(m.note) });
  for (const t of Array.isArray(input.transactions) ? input.transactions : [])
    if (t && typeof t.id === "string") out.transactions.push({ id: str(t.id), notaId: str(t.notaId), trxNo: num(t.trxNo), ts: num(t.ts), time: str(t.time), day: num(t.day), month: num(t.month), pid: str(t.pid), name: str(t.name), qty: num(t.qty), revenue: num(t.revenue), profit: num(t.profit), method: str(t.method), paid: num(t.paid) });
  out.counters.nextSku = num(input.counters?.nextSku) || 1001;
  return out;
}
