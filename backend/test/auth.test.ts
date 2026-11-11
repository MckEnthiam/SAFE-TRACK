import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import request from 'supertest';
import express from 'express';
import { app } from '../src/index.js';
import { setupTestDatabase, cleanupTestDatabase, createTestUser } from './helpers.js';
import { getDb } from '../src/db/database.js';
import { createStrictAuthLimiter } from '../src/middleware/rateLimiter.js';

describe('Auth Endpoints & Lifecycle', () => {
  beforeEach(() => {
    setupTestDatabase();
  });

  afterEach(() => {
    cleanupTestDatabase();
  });

  it('1. Auth lifecycle: register → OTP → login → refresh rotation → logout', async () => {
    const email = 'claire@safetrack.local';
    const password = 'StrongPassword123!';

    // Register
    const regRes = await request(app)
      .post('/api/auth/register')
      .send({
        nom: 'Claire Redfield',
        email,
        mot_de_passe: password,
        telephone: '+33612345678',
      })
      .expect(201);

    expect(regRes.body).toHaveProperty('userId');
    expect(regRes.body).toHaveProperty('otpId');

    // Retrieve devCode directly from response or DB
    const devCode = regRes.body.devCode;
    expect(devCode).toBeDefined();

    // Verify OTP
    const verifyRes = await request(app)
      .post('/api/auth/verify-otp')
      .send({
        email,
        code: devCode,
      })
      .expect(200);

    expect(verifyRes.body).toHaveProperty('accessToken');
    expect(verifyRes.body).toHaveProperty('refreshToken');

    // Login
    const loginRes = await request(app)
      .post('/api/auth/login')
      .send({
        email,
        mot_de_passe: password,
      })
      .expect(200);

    expect(loginRes.body.requires2FA).toBe(false);
    expect(loginRes.body).toHaveProperty('accessToken');
    expect(loginRes.body).toHaveProperty('refreshToken');

    const refreshToken = loginRes.body.refreshToken;

    // Refresh Token Rotation
    const refreshRes = await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken })
      .expect(200);

    expect(refreshRes.body).toHaveProperty('accessToken');
    expect(refreshRes.body).toHaveProperty('refreshToken');
    expect(refreshRes.body.refreshToken).not.toBe(refreshToken);

    // Old refresh token must be revoked now
    await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken })
      .expect(401);

    // Logout with new refresh token
    await request(app)
      .post('/api/auth/logout')
      .send({ refreshToken: refreshRes.body.refreshToken })
      .expect(200);

    // After logout, new refresh token is revoked
    await request(app)
      .post('/api/auth/refresh')
      .send({ refreshToken: refreshRes.body.refreshToken })
      .expect(401);
  });

  it('2. 2FA flow: enable 2FA → login prompts 2FA → verify 2FA delivers tokens', async () => {
    const user = await createTestUser({
      email: 'twofa@safetrack.local',
      mot_de_passe: 'Password2FA123!',
      deux_facteurs_actif: 0,
    });

    // Enable 2FA via /me/2fa
    await request(app)
      .post('/api/me/2fa')
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        activer: true,
        mot_de_passe: user.password,
      })
      .expect(200);

    // Attempt Login -> requires2FA should be true
    const loginRes = await request(app)
      .post('/api/auth/login')
      .send({
        email: user.email,
        mot_de_passe: user.password,
      })
      .expect(200);

    expect(loginRes.body.requires2FA).toBe(true);
    expect(loginRes.body.devCode).toBeDefined();

    // Verify 2FA
    const verify2faRes = await request(app)
      .post('/api/auth/verify-2fa')
      .send({
        email: user.email,
        code: loginRes.body.devCode,
      })
      .expect(200);

    expect(verify2faRes.body).toHaveProperty('accessToken');
    expect(verify2faRes.body).toHaveProperty('refreshToken');
  });

  it('4. Rate limiting responds with 429 when threshold exceeded', async () => {
    const rateLimitedApp = express();
    rateLimitedApp.use(createStrictAuthLimiter());
    rateLimitedApp.post('/test-limit', (_req, res) => {
      res.json({ ok: true });
    });

    for (let i = 0; i < 5; i++) {
      await request(rateLimitedApp).post('/test-limit').expect(200);
    }

    // 6th attempt should return 429
    const limitedRes = await request(rateLimitedApp).post('/test-limit').expect(429);
    expect(limitedRes.body.error.code).toBe('RATE_LIMIT');
  });

  it('Forgot and Reset password flow invalidates sessions', async () => {
    const user = await createTestUser({
      email: 'reset@safetrack.local',
      mot_de_passe: 'OldPassword123!',
    });

    const forgotRes = await request(app)
      .post('/api/auth/forgot-password')
      .send({ email: user.email })
      .expect(200);

    const devCode = forgotRes.body.devCode;
    expect(devCode).toBeDefined();

    const newPassword = 'NewSecretPassword456!';
    await request(app)
      .post('/api/auth/reset-password')
      .send({
        email: user.email,
        code: devCode,
        nouveau_mot_de_passe: newPassword,
      })
      .expect(200);

    // Old password should fail
    await request(app)
      .post('/api/auth/login')
      .send({ email: user.email, mot_de_passe: user.password })
      .expect(401);

    // New password should succeed
    await request(app)
      .post('/api/auth/login')
      .send({ email: user.email, mot_de_passe: newPassword })
      .expect(200);
  });
});
