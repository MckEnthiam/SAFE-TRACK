import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { generateRandomToken } from '../utils/crypto.js';

export function getContacts(userId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT id, concerne_id, nom, telephone, statut, contact_utilisateur_id,
           recoit_alertes, voit_position, voit_preuves, cree_le
    FROM contact_confiance WHERE concerne_id = ? AND statut != 'revoque'
  `).all(userId);
}

export function getContact(userId: string, contactId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT id, concerne_id, nom, telephone, statut, contact_utilisateur_id,
           recoit_alertes, voit_position, voit_preuves, cree_le
    FROM contact_confiance WHERE id = ? AND concerne_id = ?
  `).get(contactId, userId);
}

export function createContact(userId: string, data: { nom: string; telephone: string }) {
  const db = getDb();
  const id = uuidv4();
  db.prepare(`
    INSERT INTO contact_confiance (id, concerne_id, nom, telephone)
    VALUES (?, ?, ?, ?)
  `).run(id, userId, data.nom, data.telephone);
  return getContact(userId, id);
}

export function updateContact(userId: string, contactId: string, data: Partial<{ nom: string; telephone: string; recoit_alertes: number; voit_position: number; voit_preuves: number }>) {
  const db = getDb();
  const existing = getContact(userId, contactId);
  if (!existing) return null;

  const fields: string[] = [];
  const values: any[] = [];
  if (data.nom !== undefined) { fields.push('nom = ?'); values.push(data.nom); }
  if (data.telephone !== undefined) { fields.push('telephone = ?'); values.push(data.telephone); }
  if (data.recoit_alertes !== undefined) { fields.push('recoit_alertes = ?'); values.push(data.recoit_alertes); }
  if (data.voit_position !== undefined) { fields.push('voit_position = ?'); values.push(data.voit_position); }
  if (data.voit_preuves !== undefined) { fields.push('voit_preuves = ?'); values.push(data.voit_preuves); }

  if (fields.length > 0) {
    values.push(contactId, userId);
    db.prepare(`UPDATE contact_confiance SET ${fields.join(', ')} WHERE id = ? AND concerne_id = ?`).run(...values);
  }

  return getContact(userId, contactId);
}

export function deleteContact(userId: string, contactId: string): boolean {
  const db = getDb();
  const result = db.prepare('DELETE FROM contact_confiance WHERE id = ? AND concerne_id = ?').run(contactId, userId);
  return result.changes > 0;
}

export function createInvitation(userId: string, contactId: string) {
  const db = getDb();
  const contact = getContact(userId, contactId);
  if (!contact) return null;

  const id = uuidv4();
  const token = generateRandomToken(32);
  const expireAt = new Date(Date.now() + 7 * 24 * 60 * 60 * 1000).toISOString();

  db.prepare(`
    INSERT INTO invitation_contact (id, contact_id, token, expire_le)
    VALUES (?, ?, ?, ?)
  `).run(id, contactId, token, expireAt);

  return { id, token, expire_le: expireAt };
}

export function acceptInvitation(token: string, userId: string) {
  const db = getDb();
  const invitation = db.prepare(`
    SELECT ic.id, ic.contact_id, ic.expire_le, ic.utilise, cc.concerne_id
    FROM invitation_contact ic
    JOIN contact_confiance cc ON ic.contact_id = cc.id
    WHERE ic.token = ?
  `).get(token) as any;

  if (!invitation || invitation.utilise) {
    return null;
  }

  if (new Date(invitation.expire_le) < new Date()) {
    return null;
  }

  db.prepare('UPDATE invitation_contact SET utilise = 1 WHERE id = ?').run(invitation.id);
  db.prepare(`
    UPDATE contact_confiance SET statut = 'actif', contact_utilisateur_id = ? WHERE id = ?
  `).run(userId, invitation.contact_id);

  return db.prepare('SELECT * FROM contact_confiance WHERE id = ?').get(invitation.contact_id);
}

export function revokeContact(userId: string, contactId: string) {
  const db = getDb();
  const contact = getContact(userId, contactId);
  if (!contact) return null;

  db.prepare(`UPDATE contact_confiance SET statut = 'revoque' WHERE id = ? AND concerne_id = ?`)
    .run(contactId, userId);
  return { ...contact, statut: 'revoque' } as any;
}

export function getActiveContactsForUser(userId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT * FROM contact_confiance
    WHERE concerne_id = ? AND statut = 'actif' AND recoit_alertes = 1
  `).all(userId);
}

export function getSharedAlertsForContact(contactUserId: string) {
  const db = getDb();
  return db.prepare(`
    SELECT a.* FROM alerte a
    JOIN contact_confiance cc ON cc.concerne_id = a.concerne_id
    WHERE cc.contact_utilisateur_id = ? AND cc.statut = 'actif' AND cc.recoit_alertes = 1
  `).all(contactUserId);
}

export function isContactOfAlert(contactUserId: string, alertId: string): boolean {
  const db = getDb();
  const result = db.prepare(`
    SELECT cc.id FROM contact_confiance cc
    JOIN alerte a ON a.concerne_id = cc.concerne_id
    WHERE cc.contact_utilisateur_id = ? AND a.id = ? AND cc.statut = 'actif'
  `).get(contactUserId, alertId);
  return !!result;
}
