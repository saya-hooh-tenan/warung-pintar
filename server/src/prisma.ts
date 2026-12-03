// Satu objek PrismaClient dipakai bersama oleh auth dan endpoint sinkronisasi.
import { PrismaClient } from "@prisma/client";

export const prisma = new PrismaClient();
