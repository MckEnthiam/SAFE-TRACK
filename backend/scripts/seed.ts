#!/usr/bin/env node
/**
 * Seed script: creates test accounts
 */
import 'dotenv/config';
import { v4 as uuidv4 } from 'uuid';
import path from 'node:path';
import fs from 'node:fs';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

// Ensure data dir exists
const dataDir = path.resolve(__dirname, '../data');
if (!fs.existsSync(dataDir)) {
  fs.mkdirSync(dataDir, { recursive: true });
}

// Set test env if no JWT_SECRET
if (!process.env.JWT_SECRET) {
  process.env.JWT_SECRET = 'seed-jwt-secret-that-is-long-enough-for-seeding-purposes-1234567890';
}
if (!process.env.ENCRYPTION_MASTER_KEY) {
  process.env.ENCRYPTION_MASTER_KEY = 'a'.repeat(64);
}

const { getDb } = await import('../src/db/database.js');
const { runMigrations } = await import('../src/db/migrations.js');
const { hashPassword } = await import('../src/utils/crypto.js');

const db = getDb();
runMigrations(db);

const PASSWORD = 'MotDePasse10!';
const KODJO_PASSWORD = 'Verysecuremdp1977';

const aliceId = uuidv4();
const bobId = uuidv4();
const autoriteId = uuidv4();
const kodjoId = uuidv4();
const contactId = uuidv4();
const trackerId = uuidv4();

const aliceHash = await hashPassword(PASSWORD);
const bobHash = await hashPassword(PASSWORD);
const autoriteHash = await hashPassword(PASSWORD);
const kodjoHash = await hashPassword(KODJO_PASSWORD);

// Clear existing test users
db.prepare("DELETE FROM utilisateur WHERE email IN ('alice@test.com', 'bob@test.com', 'autorite@test.com', 'kodjoakakpo@tmail.com')").run();

// Create users
db.prepare(`
  INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, role, email_verifie)
  VALUES (?, ?, ?, ?, ?, ?, 1)
`).run(aliceId, 'Alice Martin', 'alice@test.com', '+33612345678', aliceHash, 'utilisateur');

db.prepare(`
  INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, role, email_verifie)
  VALUES (?, ?, ?, ?, ?, ?, 1)
`).run(bobId, 'Bob Dupont', 'bob@test.com', '+33698765432', bobHash, 'utilisateur');

db.prepare(`
  INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, role, email_verifie)
  VALUES (?, ?, ?, ?, ?, ?, 1)
`).run(autoriteId, 'Commissaire Legrand', 'autorite@test.com', '+33611111111', autoriteHash, 'autorite');

db.prepare(`
  INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, role, email_verifie)
  VALUES (?, ?, ?, ?, ?, ?, 1)
`).run(kodjoId, 'Kodjo Akakpo', 'kodjoakakpo@tmail.com', '+33600000001', kodjoHash, 'utilisateur');

// Bob is Alice's trusted contact
db.prepare(`
  INSERT INTO contact_confiance (id, concerne_id, nom, telephone, statut, contact_utilisateur_id, recoit_alertes, voit_position)
  VALUES (?, ?, ?, ?, ?, ?, 1, 1)
`).run(contactId, aliceId, 'Bob Dupont', '+33698765432', 'actif', bobId);

// Alice has a tracker
db.prepare(`
  INSERT INTO tracker_objet (id, concerne_id, nom, type_signal, arme, ancre_latitude, ancre_longitude, rayon_zone_m)
  VALUES (?, ?, ?, ?, ?, ?, ?, ?)
`).run(trackerId, aliceId, 'Mon Vélo', 'gps', 1, 48.8566, 2.3522, 50);

console.log('\n✅ Seed data created successfully!\n');
console.log('Test Accounts:');
console.log('══════════════════════════════════════════════════');
console.log(`Alice (utilisateur):   alice@test.com / ${PASSWORD}`);
console.log(`Bob (utilisateur):     bob@test.com / ${PASSWORD}`);
console.log(`Autorité:              autorite@test.com / ${PASSWORD}`);
console.log(`Kodjo (utilisateur):   kodjoakakpo@tmail.com / ${KODJO_PASSWORD}`);
console.log('══════════════════════════════════════════════════');
console.log('\nRelationships:');
console.log(`- Bob is Alice's trusted contact (actif)`);
console.log(`- Alice has tracker "Mon Vélo" (GPS, armed, Paris coordinates)`);

db.close();
