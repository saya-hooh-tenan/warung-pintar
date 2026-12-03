// Konfigurasi Better Auth: login email+sandi, login @username, dan token Bearer (untuk Android & Web).
import { betterAuth } from "better-auth";
import { prismaAdapter } from "better-auth/adapters/prisma";
import { username, bearer } from "better-auth/plugins";
import { prisma } from "./prisma.ts";

export const auth = betterAuth({
  database: prismaAdapter(prisma, { provider: "postgresql" }),
  emailAndPassword: { enabled: true, minPasswordLength: 6 },
  // username(): masuk dengan @username. bearer(): sesi bisa dipakai lewat header "Authorization: Bearer <token>".
  plugins: [username({ minUsernameLength: 3, maxUsernameLength: 20, usernameValidator: (name) => /^[a-z0-9_.-]+$/.test(name) }), bearer()],
  trustedOrigins: (process.env.CORS_ORIGINS ?? "*").split(","),
});
