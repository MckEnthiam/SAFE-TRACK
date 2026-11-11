import { v4 as uuidv4 } from 'uuid';
import { getDb } from '../db/database.js';
import { hashSha256 } from '../utils/crypto.js';
import { haversineDistance } from '../utils/haversine.js';

export function createTracker(userId: string, data: {
  nom: string;
  type_signal?: string;
  rayon_zone_m?: number;
  ancre_latitude?: number;
  ancre_longitude?: number;
}) {
  const db = getDb();
  const id = uuidv4();

  db.prepare(`
    INSERT INTO tracker_objet (id, concerne_id, nom, type_signal, rayon_zone_m, ancre_latitude, ancre_longitude)
    VALUES (?, ?, ?, ?, ?, ?, ?)
  `).run(
    id, userId, data.nom,
    data.type_signal || 'gps',
    data.rayon_zone_m || 50,
    data.ancre_latitude || null,
    data.ancre_longitude || null
  );

  return db.prepare('SELECT * FROM tracker_objet WHERE id = ?').get(id);
}

export function getUserTrackers(userId: string) {
  const db = getDb();
  return db.prepare('SELECT * FROM tracker_objet WHERE concerne_id = ?').all(userId);
}

export function getTracker(trackerId: string, userId?: string) {
  const db = getDb();
  if (userId) {
    return db.prepare('SELECT * FROM tracker_objet WHERE id = ? AND concerne_id = ?').get(trackerId, userId);
  }
  return db.prepare('SELECT * FROM tracker_objet WHERE id = ?').get(trackerId);
}

export function updateTracker(userId: string, trackerId: string, data: Partial<{
  nom: string;
  type_signal: string;
  statut: string;
  rayon_zone_m: number;
  ancre_latitude: number;
  ancre_longitude: number;
}>) {
  const db = getDb();
  const existing = getTracker(trackerId, userId);
  if (!existing) return null;

  const fields: string[] = [];
  const values: any[] = [];

  for (const [key, value] of Object.entries(data)) {
    if (value !== undefined) {
      fields.push(`${key} = ?`);
      values.push(value);
    }
  }

  if (fields.length > 0) {
    values.push(trackerId, userId);
    db.prepare(`UPDATE tracker_objet SET ${fields.join(', ')} WHERE id = ? AND concerne_id = ?`).run(...values);
  }

  return getTracker(trackerId, userId);
}

export function deleteTracker(userId: string, trackerId: string): boolean {
  const db = getDb();
  const result = db.prepare('DELETE FROM tracker_objet WHERE id = ? AND concerne_id = ?').run(trackerId, userId);
  return result.changes > 0;
}

export function armTracker(userId: string, trackerId: string, arm: boolean) {
  const db = getDb();
  const existing = getTracker(trackerId, userId);
  if (!existing) return null;

  db.prepare('UPDATE tracker_objet SET arme = ? WHERE id = ? AND concerne_id = ?')
    .run(arm ? 1 : 0, trackerId, userId);
  return getTracker(trackerId, userId);
}

export interface PositionUpdateResult {
  tracker: any;
  outOfZone: boolean;
  distance?: number;
}

export function updateTrackerPosition(
  userId: string,
  trackerId: string,
  latitude: number,
  longitude: number
): PositionUpdateResult | null {
  const db = getDb();
  const tracker = getTracker(trackerId, userId) as any;
  if (!tracker) return null;

  // Update position
  db.prepare(`
    UPDATE tracker_objet
    SET derniere_latitude = ?, derniere_longitude = ?, derniere_position_le = datetime('now')
    WHERE id = ? AND concerne_id = ?
  `).run(latitude, longitude, trackerId, userId);

  // Store in position_gps
  db.prepare(`
    INSERT INTO position_gps (id, tracker_id, latitude, longitude, horodatage)
    VALUES (?, ?, ?, ?, datetime('now'))
  `).run(uuidv4(), trackerId, latitude, longitude);

  // Check zone
  let outOfZone = false;
  let distance: number | undefined;

  if (tracker.arme && tracker.ancre_latitude != null && tracker.ancre_longitude != null) {
    distance = haversineDistance(
      tracker.ancre_latitude, tracker.ancre_longitude,
      latitude, longitude
    );
    outOfZone = distance > tracker.rayon_zone_m;
  }

  const updated = getTracker(trackerId, userId);
  return { tracker: updated, outOfZone, distance };
}

export function getTrackerTrajet(userId: string, trackerId: string) {
  const db = getDb();
  const tracker = getTracker(trackerId, userId);
  if (!tracker) return null;

  return db.prepare(`
    SELECT * FROM position_gps WHERE tracker_id = ? ORDER BY horodatage ASC
  `).all(trackerId);
}
