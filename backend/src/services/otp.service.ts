import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { generateOtpCode, hashSha256 } from '../utils/crypto.js';
import { getMailProvider } from './mail.service.js';

const OTP_EXPIRY_MINUTES = 10;
const MAX_ATTEMPTS = 5;

export interface OtpResult {
  otpId: string;
  devCode?: string;
}

export async function createOtp(
  email: string,
  type: 'verification' | 'deux_facteurs' | 'reset_mdp',
  utilisateurId?: string
): Promise<OtpResult> {
  const db = getDb();
  const code = generateOtpCode();
  const codeHash = hashSha256(code);
  const id = uuidv4();

  const expireAt = new Date(Date.now() + OTP_EXPIRY_MINUTES * 60000).toISOString();

  db.prepare(`
    INSERT INTO code_otp (id, utilisateur_id, email, code_hash, type, expire_le)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(id, utilisateurId || null, email, codeHash, type, expireAt);

  // Send email
  const mail = getMailProvider();
  await mail.sendMail(
    email,
    `SafeTrack - Votre code de vérification`,
    `<h2>SafeTrack</h2><p>Votre code de vérification est: <strong>${code}</strong></p><p>Ce code expire dans ${OTP_EXPIRY_MINUTES} minutes.</p>`
  );

  const { config } = await import('../config/index.js');
  const result: OtpResult = { otpId: id };
  if (config.isDev) {
    result.devCode = code;
  }
  return result;
}

export function verifyOtp(
  email: string,
  code: string,
  type: 'verification' | 'deux_facteurs' | 'reset_mdp'
): { valid: boolean; otpId?: string; utilisateurId?: string | null } {
  const db = getDb();
  const codeHash = hashSha256(code);

  const otp = db.prepare(`
    SELECT id, utilisateur_id, tentatives, max_tentatives, expire_le, utilise
    FROM code_otp
    WHERE email = ? AND type = ? AND utilise = 0
    ORDER BY cree_le DESC LIMIT 1
  `).get(email, type) as any;

  if (!otp) {
    return { valid: false };
  }

  if (otp.utilise) {
    return { valid: false };
  }

  if (new Date(otp.expire_le) < new Date()) {
    return { valid: false };
  }

  if (otp.tentatives >= otp.max_tentatives) {
    return { valid: false };
  }

  // Check code
  const storedOtp = db.prepare(`
    SELECT id FROM code_otp WHERE id = ? AND code_hash = ?
  `).get(otp.id, codeHash) as any;

  if (!storedOtp) {
    // Increment attempts
    db.prepare(`UPDATE code_otp SET tentatives = tentatives + 1 WHERE id = ?`).run(otp.id);
    return { valid: false };
  }

  // Mark as used
  db.prepare(`UPDATE code_otp SET utilise = 1 WHERE id = ?`).run(otp.id);

  return { valid: true, otpId: otp.id, utilisateurId: otp.utilisateur_id };
}
