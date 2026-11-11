import rateLimit from 'express-rate-limit';
import { config } from '../config/index.js';

export const generalLimiter = rateLimit({
  windowMs: config.rateLimitWindowMs,
  max: config.isTest ? 10000 : config.rateLimitMax,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: { code: 'RATE_LIMIT', message: 'Trop de requêtes, réessayez plus tard' } },
});

export const authLimiter = rateLimit({
  windowMs: config.rateLimitWindowMs,
  max: config.isTest ? 10000 : config.authRateLimitMax,
  standardHeaders: true,
  legacyHeaders: false,
  message: { error: { code: 'RATE_LIMIT', message: 'Trop de tentatives, réessayez plus tard' } },
});

export function createStrictAuthLimiter() {
  return rateLimit({
    windowMs: 60000,
    max: 5,
    standardHeaders: true,
    legacyHeaders: false,
    message: { error: { code: 'RATE_LIMIT', message: 'Trop de tentatives, réessayez plus tard' } },
  });
}
