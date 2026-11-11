import { v4 as uuidv4 } from 'uuid';
import { createTestDb, setDb, closeDb } from '../src/db/database.js';
import { runMigrations } from '../src/db/migrations.js';
import { hashPassword } from '../src/utils/crypto.js';
import { signAccessToken } from '../src/utils/jwt.js';

export function setupTestDatabase() {
  const testDb = createTestDb();
  setDb(testDb);
  runMigrations(testDb);
  return testDb;
}

export function cleanupTestDatabase() {
  closeDb();
}

export async function createTestUser(options: {
  nom?: string;
  email: string;
  mot_de_passe?: string;
  role?: 'utilisateur' | 'autorite';
  email_verifie?: number;
  deux_facteurs_actif?: number;
}) {
  const db = (await import('../src/db/database.js')).getDb();
  const id = uuidv4();
  const nom = options.nom || 'Test User';
  const email = options.email;
  const password = options.mot_de_passe || 'MotDePasse10!';
  const role = options.role || 'utilisateur';
  const email_verifie = options.email_verifie !== undefined ? options.email_verifie : 1;
  const deux_facteurs_actif = options.deux_facteurs_actif || 0;
  const hash = await hashPassword(password);

  db.prepare(`
    INSERT INTO utilisateur (id, nom, email, telephone, mot_de_passe_hash, deux_facteurs_actif, role, email_verifie)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
  `).run(id, nom, email, '+33600000000', hash, deux_facteurs_actif, role, email_verifie);

  const token = signAccessToken({ userId: id, role });

  return { id, nom, email, role, token, password };
}
