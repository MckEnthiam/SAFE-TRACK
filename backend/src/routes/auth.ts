import { Router } from 'express';
import { z } from 'zod';
import { validate } from '../middleware/validate.js';
import { authLimiter } from '../middleware/rateLimiter.js';
import {
  register, verifyEmail, login, verify2FA,
  refreshTokens, logout, forgotPassword, resetPassword
} from '../services/auth.service.js';
import { config } from '../config/index.js';

const router = Router();

const registerSchema = z.object({
  nom: z.string().min(1).max(100),
  email: z.string().email(),
  mot_de_passe: z.string().min(10, 'Le mot de passe doit contenir au moins 10 caractères'),
  telephone: z.string().optional(),
});

const verifyOtpSchema = z.object({
  email: z.string().email(),
  code: z.string().length(6),
});

const loginSchema = z.object({
  email: z.string().email(),
  mot_de_passe: z.string().min(1),
});

const refreshSchema = z.object({
  refreshToken: z.string().min(1),
});

const forgotSchema = z.object({
  email: z.string().email(),
});

const resetSchema = z.object({
  email: z.string().email(),
  code: z.string().length(6),
  nouveau_mot_de_passe: z.string().min(10),
});

router.post('/register', authLimiter, validate(registerSchema), async (req, res, next) => {
  try {
    const result = await register(req.body);
    res.status(201).json(result);
  } catch (err) {
    next(err);
  }
});

router.post('/verify-otp', authLimiter, validate(verifyOtpSchema), async (req, res, next) => {
  try {
    const tokens = await verifyEmail(req.body.email, req.body.code);
    res.json(tokens);
  } catch (err) {
    next(err);
  }
});

router.post('/login', authLimiter, validate(loginSchema), async (req, res, next) => {
  try {
    const result = await login(req.body.email, req.body.mot_de_passe);
    res.json(result);
  } catch (err) {
    next(err);
  }
});

router.post('/verify-2fa', authLimiter, validate(verifyOtpSchema), async (req, res, next) => {
  try {
    const result = await verify2FA(req.body.email, req.body.code);
    res.json(result);
  } catch (err) {
    next(err);
  }
});

router.post('/refresh', validate(refreshSchema), async (req, res, next) => {
  try {
    const tokens = await refreshTokens(req.body.refreshToken);
    res.json(tokens);
  } catch (err) {
    next(err);
  }
});

router.post('/logout', validate(refreshSchema), async (req, res, next) => {
  try {
    logout(req.body.refreshToken);
    res.json({ message: 'Déconnecté avec succès' });
  } catch (err) {
    next(err);
  }
});

router.post('/forgot-password', authLimiter, validate(forgotSchema), async (req, res, next) => {
  try {
    const result = await forgotPassword(req.body.email);
    res.json(result);
  } catch (err) {
    next(err);
  }
});

router.post('/reset-password', authLimiter, validate(resetSchema), async (req, res, next) => {
  try {
    const result = await resetPassword(req.body.email, req.body.code, req.body.nouveau_mot_de_passe);
    res.json(result);
  } catch (err) {
    next(err);
  }
});

export default router;
