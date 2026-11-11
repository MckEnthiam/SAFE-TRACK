import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { decryptData } from './encryption.service.js';
import { getStorageProvider } from './storage.service.js';
import { hashSha256Buffer } from '../utils/crypto.js';

export function getEvidenceWithDecryption(evidenceId: string) {
  const db = getDb();
  const evidence = db.prepare(`
    SELECT p.*, c.vecteur_init, c.cle_enveloppee
    FROM preuve p
    LEFT JOIN chiffrement c ON p.chiffrement_id = c.id
    WHERE p.id = ?
  `).get(evidenceId) as any;

  return evidence;
}

export async function decryptEvidence(evidenceId: string): Promise<{ data: Buffer; hash: string } | null> {
  const evidence = getEvidenceWithDecryption(evidenceId) as any;
  if (!evidence) return null;

  const storage = getStorageProvider();
  const encryptedData = await storage.read(evidence.chemin_stockage);

  const decryptedData = decryptData({
    encryptedData,
    wrappedKey: evidence.cle_enveloppee,
    iv: evidence.vecteur_init,
  });

  const hash = hashSha256Buffer(decryptedData);
  return { data: decryptedData, hash };
}

export function logAudit(
  utilisateurId: string,
  action: string,
  ressourceType: string,
  ressourceId: string,
  details?: string,
  ip?: string
) {
  const db = getDb();
  db.prepare(`
    INSERT INTO journal_audit (id, utilisateur_id, action, ressource_type, ressource_id, details, ip)
    VALUES (?, ?, ?, ?, ?, ?, ?)
  `).run(uuidv4(), utilisateurId, action, ressourceType, ressourceId, details || null, ip || null);
}

export function createAuthorityRequest(
  autoriteId: string,
  alerteId: string,
  motif: string,
  numeroDossier: string
) {
  const db = getDb();
  const id = uuidv4();
  const expireAt = new Date(Date.now() + 72 * 60 * 60 * 1000).toISOString();

  db.prepare(`
    INSERT INTO demande_autorite (id, alerte_id, autorite_id, motif, numero_dossier, expire_le)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(id, alerteId, autoriteId, motif, numeroDossier, expireAt);

  return db.prepare('SELECT * FROM demande_autorite WHERE id = ?').get(id);
}

export function getAuthorityRequests(autoriteId: string) {
  const db = getDb();
  return db.prepare('SELECT * FROM demande_autorite WHERE autorite_id = ?').all(autoriteId);
}

export function getUserAuthorityRequests(userId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT da.* FROM demande_autorite da
    JOIN alerte a ON da.alerte_id = a.id
    WHERE a.concerne_id = ? AND da.statut = 'en_attente'
  `).all(userId);
}

export function approveRequest(requestId: string, userId: string) {
  const db = getDb();
  const request = db.prepare(`
    SELECT da.* FROM demande_autorite da
    JOIN alerte a ON da.alerte_id = a.id
    WHERE da.id = ? AND a.concerne_id = ?
  `).get(requestId, userId) as any;

  if (!request) return null;

  const expireAt = new Date(Date.now() + 72 * 60 * 60 * 1000).toISOString();
  db.prepare(`
    UPDATE demande_autorite SET statut = 'approuvee', expire_le = ? WHERE id = ?
  `).run(expireAt, requestId);

  return db.prepare('SELECT * FROM demande_autorite WHERE id = ?').get(requestId);
}

export function denyRequest(requestId: string, userId: string) {
  const db = getDb();
  const request = db.prepare(`
    SELECT da.* FROM demande_autorite da
    JOIN alerte a ON da.alerte_id = a.id
    WHERE da.id = ? AND a.concerne_id = ?
  `).get(requestId, userId) as any;

  if (!request) return null;

  db.prepare(`UPDATE demande_autorite SET statut = 'refusee' WHERE id = ?`).run(requestId);
  return db.prepare('SELECT * FROM demande_autorite WHERE id = ?').get(requestId);
}

export function getApprovedRequest(requestId: string, autoriteId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT * FROM demande_autorite
    WHERE id = ? AND autorite_id = ? AND statut = 'approuvee' AND expire_le > datetime('now')
  `).get(requestId, autoriteId);
}

export function getAuditLogs(ressourceType?: string, ressourceId?: string) {
  const db = getDb();
  if (ressourceType && ressourceId) {
    return db.prepare(`
      SELECT * FROM journal_audit WHERE ressource_type = ? AND ressource_id = ?
      ORDER BY horodatage DESC
    `).all(ressourceType, ressourceId);
  }
  return db.prepare('SELECT * FROM journal_audit ORDER BY horodatage DESC LIMIT 100').all();
}
