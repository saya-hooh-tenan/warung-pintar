# WarungPintar Server (Better Auth + Prisma)

## 1. Persiapan (sekali saja)
```bash
cd server
npm install
cp .env.example .env        # lalu isi .env (lihat di bawah)
```
Isi `server/.env`:
- `DATABASE_URL` : alamat database PostgreSQL Anda (mis. dari Neon / Supabase / Railway).
  Contoh: `postgresql://user:password@host:5432/dbname?sslmode=require`
- `BETTER_AUTH_SECRET` : teks acak min. 32 karakter. Buat dengan `openssl rand -base64 32`.
- `BETTER_AUTH_URL` : alamat server ini (lokal: `http://localhost:3000`).
- `CORS_ORIGINS` : `*` untuk uji lokal; untuk produksi isi alamat web Anda.

> Pakai MySQL/SQLite? Ubah `provider` di `prisma/schema.prisma` DAN di `src/auth.ts` (`prismaAdapter(..., { provider })`). Untuk SQLite hapus `@db.Text`.

## 2. Membuat tabel
```bash
npx prisma migrate dev --name init     # membuat tabel user, session, account, verification, warung_store_data
npx prisma generate
```

## 3. Menjalankan
```bash
npm run dev          # http://localhost:3000   (cek: http://localhost:3000/api/health)
npm run test:merge   # uji logika penggabungan data (tidak butuh database)
```

## 4. Menghubungkan klien
- **Web**: buka `web/login.html` (mis. dengan ekstensi Live Server atau `npx serve web`).
  Alamat server diatur di `web/js/auth.js` (`API_BASE`, default `http://localhost:3000`),
  atau lewat konsol browser: `localStorage.setItem("wp_api_base","http://IP-SERVER:3000")`.
- **Android**: ubah `SERVER_URL` di `app/src/main/java/com/example/warungpintar/util/SyncManager.java`.
  Emulator memakai `http://10.0.2.2:3000`; HP asli memakai IP LAN komputer (mis. `http://192.168.1.10:3000`).
  Untuk internet publik gunakan HTTPS dan hapus `android:usesCleartextTraffic="true"` di AndroidManifest.

## Endpoint
| Endpoint | Fungsi |
|---|---|
| `POST /api/auth/sign-up/email` | daftar (`email`, `password`, `name`, `username`) |
| `POST /api/auth/sign-in/username` | masuk (`username`, `password`) -> token di header `set-auth-token` |
| `GET /api/auth/get-session` | cek sesi (header `Authorization: Bearer <token>`) |
| `POST /api/auth/sign-out` | keluar |
| `GET /api/store/sync` | ambil data toko |
| `POST /api/store/sync` | kirim data klien -> digabung per-record dengan data server -> hasil gabungan dikembalikan |
