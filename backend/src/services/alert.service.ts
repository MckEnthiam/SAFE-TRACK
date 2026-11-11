import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { generateRandomToken, hashSha256Buffer } from '../utils/crypto.js';
import { encryptData } from './encryption.service.js';
import { getStorageProvider } from './storage.service.js';
import { getActiveContactsForUser } from './contact.service.js';

export function createAlert(userId: string, data: {
  type: string;
  mode_declenchement: string;
  tracker_id?: string;
}) {
  const db = getDb();
  const id = uuidv4();
  const jeton = generateRandomToken(32);

  db.prepare(`
    INSERT INTO alerte (id, concerne_id, tracker_id, type, mode_declenchement, jeton_partage)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(id, userId, data.tracker_id || null, data.type, data.mode_declenchement, jeton);

  const alert = db.prepare('SELECT * FROM alerte WHERE id = ?').get(id);

  // Create notifications for active contacts
  const contacts = getActiveContactsForUser(userId);
  for (const contact of contacts as any[]) {
    db.prepare(`
      INSERT INTO notification (id, alerte_id, contact_id, type, canal)
      VALUES (?, ?, ?, ?, ?)
    `).run(uuidv4(), id, contact.id, 'alerte_demarree', 'socket');
  }

  return alert;
}

export function getUserAlerts(userId: string, filters?: { statut?: string; type?: string }) {
  const db = getDb();
  let sql = 'SELECT * FROM alerte WHERE concerne_id = ?';
  const params: any[] = [userId];

  if (filters?.statut) {
    sql += ' AND statut = ?';
    params.push(filters.statut);
  }
  if (filters?.type) {
    sql += ' AND type = ?';
    params.push(filters.type);
  }

  sql += ' ORDER BY date_debut DESC';
  return db.prepare(sql).all(...params);
}

export function getAlert(alertId: string, userId?: string) {
  const db = getDb();
  if (userId) {
    return db.prepare('SELECT * FROM alerte WHERE id = ? AND concerne_id = ?').get(alertId, userId);
  }
  return db.prepare('SELECT * FROM alerte WHERE id = ?').get(alertId);
}

export function getAlertByToken(jeton: string) {
  const db = getDb();
  return db.prepare('SELECT * FROM alerte WHERE jeton_partage = ?').get(jeton);
}

export function addPositions(alertId: string, positions: Array<{
  latitude: number;
  longitude: number;
  precision_m?: number;
  horodatage?: string;
}>) {
  const db = getDb();
  const stmt = db.prepare(`
    INSERT INTO position_gps (id, alerte_id, latitude, longitude, precision_m, horodatage)
    VALUES (?, ?, ?, ?, ?, ?)
  `);

  const insertMany = db.transaction((items: typeof positions) => {
    for (const pos of items) {
      stmt.run(
        uuidv4(),
        alertId,
        pos.latitude,
        pos.longitude,
        pos.precision_m || null,
        pos.horodatage || new Date().toISOString()
      );
    }
  });

  insertMany(positions);
  return positions.length;
}

export function getPositions(alertId: string) {
  const db = getDb();
  return db.prepare('SELECT * FROM position_gps WHERE alerte_id = ? ORDER BY horodatage ASC').all(alertId);
}

export async function addEvidence(alertId: string, file: Buffer, mimetype: string) {
  const db = getDb();
  const evidenceId = uuidv4();

  // Compute hash of original data
  const hashIntegrite = hashSha256Buffer(file);

  // Encrypt
  const { encryptedData, wrappedKey, iv } = encryptData(file);

  // Store encryption metadata
  const chiffrementId = uuidv4();
  db.prepare(`
    INSERT INTO chiffrement (id, algorithme, longueur_cle, vecteur_init, cle_enveloppee)
    VALUES (?, 'AES-256-GCM', 256, ?, ?)
  `).run(chiffrementId, iv, wrappedKey);

  // Store file
  const filePath = `${alertId}/${evidenceId}.enc`;
  const storage = getStorageProvider();
  await storage.save(filePath, encryptedData);

  // Store metadata
  db.prepare(`
    INSERT INTO preuve (id, alerte_id, type, chemin_stockage, taille, hash_integrite, est_chiffre, chiffrement_id)
    VALUES (?, ?, ?, ?, ?, ?, 1, ?)
  `).run(evidenceId, alertId, 'audio', filePath, file.length, hashIntegrite, chiffrementId);

  return {
    id: evidenceId,
    alerte_id: alertId,
    type: 'audio',
    taille: file.length,
    hash_integrite: hashIntegrite,
    est_chiffre: 1,
    chiffrement_id: chiffrementId,
    cree_le: new Date().toISOString(),
  };
}

export function endAlert(alertId: string) {
  const db = getDb();
  db.prepare(`
    UPDATE alerte SET statut = 'terminee', date_fin = datetime('now') WHERE id = ?
  `).run(alertId);
  return db.prepare('SELECT * FROM alerte WHERE id = ?').get(alertId);
}

export function getEvidences(alertId: string) {
  const db = getDb();
  return db.prepare('SELECT * FROM preuve WHERE alerte_id = ?').all(alertId);
}

export function getEvidence(evidenceId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT p.*, c.vecteur_init, c.cle_enveloppee
    FROM preuve p
    LEFT JOIN chiffrement c ON p.chiffrement_id = c.id
    WHERE p.id = ?
  `).get(evidenceId);
}
