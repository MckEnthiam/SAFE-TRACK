import dotenv from 'dotenv';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
dotenv.config({ path: path.resolve(__dirname, '../../.env') });

function requireEnv(key: string, minLength?: number): string {
  const val = process.env[key];
  if (!val) {
    throw new Error(`Missing required environment variable: ${key}`);
  }
  if (minLength && val.length < minLength) {
    throw new Error(`${key} is too short (min ${minLength} chars, got ${val.length})`);
  }
  return val;
}

const isTest = process.env.NODE_ENV === 'test' || process.env.VITEST === 'true';
const isDev = process.env.NODE_ENV === 'development' || isTest;

export const config = {
  port: parseInt(process.env.PORT || '3000', 10),
  nodeEnv: process.env.NODE_ENV || 'development',
  isDev,
  isTest,

  jwtSecret: isTest ? 'test-jwt-secret-that-is-long-enough-for-testing-purposes-1234567890' : requireEnv('JWT_SECRET', 32),
  jwtAccessExpiry: process.env.JWT_ACCESS_EXPIRY || '15m',
  jwtRefreshExpiry: process.env.JWT_REFRESH_EXPIRY || '7d',

  encryptionMasterKey: isTest ? 'a'.repeat(64) : requireEnv('ENCRYPTION_MASTER_KEY', 64),

  dbPath: process.env.DB_PATH || path.resolve(__dirname, '../../data/safetrack.db'),

  smtp: {
    host: process.env.SMTP_HOST,
    port: parseInt(process.env.SMTP_PORT || '587', 10),
    user: process.env.SMTP_USER,
    pass: process.env.SMTP_PASS,
    from: process.env.SMTP_FROM || 'noreply@safetrack.app',
  },

  corsOrigin: process.env.CORS_ORIGIN || '*',

  rateLimitWindowMs: parseInt(process.env.RATE_LIMIT_WINDOW_MS || '60000', 10),
  rateLimitMax: parseInt(process.env.RATE_LIMIT_MAX || '100', 10),
  authRateLimitMax: parseInt(process.env.AUTH_RATE_LIMIT_MAX || '5', 10),
};
