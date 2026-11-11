import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { hashPassword, verifyPassword, generateRandomToken, hashSha256 } from '../utils/crypto.js';
import { signAccessToken, signRefreshToken } from '../utils/jwt.js';
import { createOtp, verifyOtp } from './otp.service.js';

export interface RegisterInput {
  nom: string;
  email: string;
  mot_de_passe: string;
  telephone?: string;
  role?: string;
}

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
}

export async function register(input: RegisterInput) {
  const db = getDb();

  // Check if email already exists (verified user)
  const existing = db.prepare(
    'SELECT id FROM utilisateur WHERE email = ? AND email_verifie = 1'
  ).get(input.email) as any;

  if (existing) {
    const err: any = new Error('Cet email est déjà utilisé');
    err.statusCode = 409;
    err.code = 'EMAIL_EXISTS';
    throw err;
  }

  // Remove any unverified users with same email
  db.prepare('DELETE FROM utilisateur WHERE email = ? AND email_verifie = 0').run(input.email);

  const id = uuidv4();
  const passwordHash = await hashPassword(input.mot_de_passe);

  db.prepare(`
    INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, role, email_verifie)
    VALUES (?, ?, ?, ?, ?, ?, 0)
  `).run(id, input.nom, input.email, input.telephone || null, passwordHash, input.role || 'utilisateur');

  // Send OTP
  const otpResult = await createOtp(input.email, 'verification', id);

  return { userId: id, ...otpResult };
}

export async function verifyEmail(email: string, code: string) {
  const result = verifyOtp(email, code, 'verification');
  if (!result.valid) {
    const err: any = new Error('Code invalide ou expiré');
    err.statusCode = 400;
    err.code = 'INVALID_OTP';
    throw err;
  }

  const db = getDb();
  db.prepare('UPDATE utilisateur SET email_verifie = 1 WHERE email = ?').run(email);

  const user = db.prepare('SELECT id, role FROM utilisateur WHERE email = ?').get(email) as any;
  if (!user) {
    const err: any = new Error('Utilisateur non trouvé');
    err.statusCode = 404;
    err.code = 'NOT_FOUND';
    throw err;
  }

  return generateTokens(user.id, user.role);
}

export async function login(email: string, password: string) {
  const db = getDb();
  const user = db.prepare(
    'SELECT id, nom, email, mot_de_passe_hash, deux_facteurs_actif, role, email_verifie FROM utilisateur WHERE email = ?'
  ).get(email) as any;

  if (!user || !user.email_verifie) {
    const err: any = new Error('Identifiants incorrects');
    err.statusCode = 401;
    err.code = 'INVALID_CREDENTIALS';
    throw err;
  }

  const valid = await verifyPassword(password, user.mot_de_passe_hash);
  if (!valid) {
    const err: any = new Error('Identifiants incorrects');
    err.statusCode = 401;
    err.code = 'INVALID_CREDENTIALS';
    throw err;
  }

  if (user.deux_facteurs_actif) {
    const otpResult = await createOtp(email, 'deux_facteurs', user.id);
    return { requires2FA: true, ...otpResult };
  }

  const tokens = await generateTokens(user.id, user.role);
  return { requires2FA: false, ...tokens };
}

export async function verify2FA(email: string, code: string) {
  const result = verifyOtp(email, code, 'deux_facteurs');
  if (!result.valid) {
    const err: any = new Error('Code 2FA invalide ou expiré');
    err.statusCode = 400;
    err.code = 'INVALID_OTP';
    throw err;
  }

  const db = getDb();
  const user = db.prepare('SELECT id, role FROM utilisateur WHERE email = ?').get(email) as any;
  if (!user) {
    const err: any = new Error('Utilisateur non trouvé');
    err.statusCode = 404;
    err.code = 'NOT_FOUND';
    throw err;
  }

  return generateTokens(user.id, user.role);
}

export async function refreshTokens(oldRefreshToken: string) {
  const db = getDb();
  const tokenHash = hashSha256(oldRefreshToken);

  const stored = db.prepare(`
    SELECT id, utilisateur_id, expire_le, revoque
    FROM refresh_token WHERE token_hash = ?
  `).get(tokenHash) as any;

  if (!stored || stored.revoque) {
    const err: any = new Error('Token invalide');
    err.statusCode = 401;
    err.code = 'INVALID_TOKEN';
    throw err;
  }

  if (new Date(stored.expire_le) < new Date()) {
    const err: any = new Error('Token expiré');
    err.statusCode = 401;
    err.code = 'TOKEN_EXPIRED';
    throw err;
  }

  // Revoke old token
  db.prepare('UPDATE refresh_token SET revoque = 1 WHERE id = ?').run(stored.id);

  const user = db.prepare('SELECT id, role FROM utilisateur WHERE id = ?').get(stored.utilisateur_id) as any;
  if (!user) {
    const err: any = new Error('Utilisateur non trouvé');
    err.statusCode = 404;
    err.code = 'NOT_FOUND';
    throw err;
  }

  return generateTokens(user.id, user.role);
}

export function logout(refreshToken: string): void {
  const db = getDb();
  const tokenHash = hashSha256(refreshToken);
  db.prepare('UPDATE refresh_token SET revoque = 1 WHERE token_hash = ?').run(tokenHash);
}

export async function forgotPassword(email: string) {
  const db = getDb();
  const user = db.prepare('SELECT id FROM utilisateur WHERE email = ? AND email_verifie = 1').get(email) as any;
  if (!user) {
    // Don't reveal if email exists
    return { message: 'Si cet email existe, un code a été envoyé' };
  }
  const otpResult = await createOtp(email, 'reset_mdp', user.id);
  return { message: 'Si cet email existe, un code a été envoyé', ...otpResult };
}

export async function resetPassword(email: string, code: string, newPassword: string) {
  const result = verifyOtp(email, code, 'reset_mdp');
  if (!result.valid) {
    const err: any = new Error('Code invalide ou expiré');
    err.statusCode = 400;
    err.code = 'INVALID_OTP';
    throw err;
  }

  const db = getDb();
  const passwordHash = await hashPassword(newPassword);
  db.prepare('UPDATE utilisateur SET mot_de_passe_hash = ? WHERE email = ?').run(passwordHash, email);

  // Invalidate all sessions
  const user = db.prepare('SELECT id FROM utilisateur WHERE email = ?').get(email) as any;
  if (user) {
    db.prepare('UPDATE refresh_token SET revoque = 1 WHERE utilisateur_id = ?').run(user.id);
  }

  return { message: 'Mot de passe réinitialisé' };
}

async function generateTokens(userId: string, role: string): Promise<AuthTokens> {
  const db = getDb();
  const accessToken = signAccessToken({ userId, role });
  const rawRefreshToken = generateRandomToken(64);
  const refreshTokenHash = hashSha256(rawRefreshToken);
  const expireAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();

  db.prepare(`
    INSERT INTO refresh_token (id, utilisateur_id, token_hash, expire_le)
    VALUES (?, ?, ?, ?)
  `).run(uuidv4(), userId, refreshTokenHash, expireAt);

  return { accessToken, refreshToken: rawRefreshToken };
}
