// Uji merge: dua perangkat membuat transaksi/produk berbeda -> hasil gabungan tidak boleh ada yang hilang.
import assert from "node:assert/strict";
import { emptyPayload, mergePayloads, computeStock, sanitize } from "../src/merge.ts";

const base = emptyPayload();
base.products.push({ id: "p1", name: "Indomie", category: "Makanan", emoji: "🍜", sku: 1001, cost: 2500, sell: 3500, baseStock: 40, baseAt: 1000, updatedAt: 1000 });

// Perangkat A menjual 2, perangkat B menjual 3 (keduanya dari dasar yang sama)
const A = structuredClone(base), B = structuredClone(base);
A.movements.push({ id: "mA", ts: 2000, time: "t", pid: "p1", name: "Indomie", type: "Keluar", qty: 2, delta: -2, note: "Penjualan #A" });
A.transactions.push({ id: "NA|p1", notaId: "NA", trxNo: 1, ts: 2000, time: "t", day: 1, month: 1, pid: "p1", name: "Indomie", qty: 2, revenue: 7000, profit: 2000, method: "Cash", paid: 10000 });
B.movements.push({ id: "mB", ts: 2500, time: "t", pid: "p1", name: "Indomie", type: "Keluar", qty: 3, delta: -3, note: "Penjualan #B" });
B.transactions.push({ id: "NB|p1", notaId: "NB", trxNo: 1, ts: 2500, time: "t", day: 1, month: 1, pid: "p1", name: "Indomie", qty: 3, revenue: 10500, profit: 3000, method: "QRIS", paid: 10500 });
B.products.push({ id: "p2", name: "Aqua", category: "Minuman", emoji: "💧", sku: 1002, cost: 3000, sell: 4000, baseStock: 10, baseAt: 2600, updatedAt: 2600 });

const m1 = mergePayloads(A, B), m2 = mergePayloads(B, A);
assert.deepEqual(m1, m2, "merge harus komutatif (urutan perangkat tidak berpengaruh)");
assert.equal(m1.transactions.length, 2, "transaksi dua perangkat harus sama-sama ada");
assert.equal(m1.movements.length, 2);
assert.equal(computeStock(m1.products[0], m1.movements), 35, "40 - 2 - 3 = 35");
assert.deepEqual(mergePayloads(m1, m1), m1, "merge harus idempoten");

// Hapus produk di A (tombstone lebih baru) -> tetap terhapus walau B masih punya
const C = structuredClone(m1); C.products[0] = { ...C.products[0], deleted: true, updatedAt: 3000 };
assert.equal(mergePayloads(C, B).products.find((p) => p.id === "p1")!.deleted, true);

// Edit nama di D (lebih baru) menang atas B
const D = structuredClone(base); D.products[0] = { ...D.products[0], name: "Indomie Goreng", updatedAt: 5000 };
assert.equal(mergePayloads(D, B).products[0].name, "Indomie Goreng");

// sanitize menolak data rusak
assert.equal(sanitize({ products: [{ foo: 1 }] }).products.length, 0);
console.log("SEMUA TES MERGE LULUS");
