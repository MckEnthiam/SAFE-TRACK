-- SafeTrack Initial Schema Migration
-- Version: 001

CREATE TABLE IF NOT EXISTS utilisateur (
  id TEXT PRIMARY KEY,
  nom TEXT NOT NULL,
  email TEXT UNIQUE NOT NULL COLLATE NOCASE,
  telephone TEXT,
  mot_de_passe_hash TEXT NOT NULL,
  deux_facteurs_actif INTEGER NOT NULL DEFAULT 0,
  role TEXT NOT NULL DEFAULT 'utilisateur' CHECK(role IN ('utilisateur', 'autorite')),
  email_verifie INTEGER NOT NULL DEFAULT 0,
  consentement_localisation INTEGER NOT NULL DEFAULT 0,
  consentement_micro INTEGER NOT NULL DEFAULT 0,
  date_consentement TEXT,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS code_otp (
  id TEXT PRIMARY KEY,
  utilisateur_id TEXT,
  email TEXT NOT NULL,
  code_hash TEXT NOT NULL,
  type TEXT NOT NULL CHECK(type IN ('verification', 'deux_facteurs', 'reset_mdp')),
  tentatives INTEGER NOT NULL DEFAULT 0,
  max_tentatives INTEGER NOT NULL DEFAULT 5,
  expire_le TEXT NOT NULL,
  utilise INTEGER NOT NULL DEFAULT 0,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS refresh_token (
  id TEXT PRIMARY KEY,
  utilisateur_id TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL,
  expire_le TEXT NOT NULL,
  revoque INTEGER NOT NULL DEFAULT 0,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS contact_confiance (
  id TEXT PRIMARY KEY,
  concerne_id TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
  nom TEXT NOT NULL,
  telephone TEXT NOT NULL,
  statut TEXT NOT NULL DEFAULT 'en_attente' CHECK(statut IN ('en_attente', 'actif', 'revoque')),
  contact_utilisateur_id TEXT REFERENCES utilisateur(id),
  recoit_alertes INTEGER NOT NULL DEFAULT 1,
  voit_position INTEGER NOT NULL DEFAULT 1,
  voit_preuves INTEGER NOT NULL DEFAULT 0,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS invitation_contact (
  id TEXT PRIMARY KEY,
  contact_id TEXT NOT NULL REFERENCES contact_confiance(id) ON DELETE CASCADE,
  token TEXT UNIQUE NOT NULL,
  expire_le TEXT NOT NULL,
  utilise INTEGER NOT NULL DEFAULT 0,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS tracker_objet (
  id TEXT PRIMARY KEY,
  concerne_id TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
  nom TEXT NOT NULL,
  type_signal TEXT NOT NULL DEFAULT 'gps' CHECK(type_signal IN ('gps', 'bluetooth', 'telephone')),
  statut TEXT NOT NULL DEFAULT 'actif' CHECK(statut IN ('actif', 'inactif')),
  arme INTEGER NOT NULL DEFAULT 0,
  rayon_zone_m REAL NOT NULL DEFAULT 50,
  ancre_latitude REAL,
  ancre_longitude REAL,
  derniere_latitude REAL,
  derniere_longitude REAL,
  derniere_position_le TEXT,
  cle_appareil_hash TEXT,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS alerte (
  id TEXT PRIMARY KEY,
  concerne_id TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
  tracker_id TEXT REFERENCES tracker_objet(id),
  type TEXT NOT NULL CHECK(type IN ('SOS', 'CHUTE', 'IMMOBILITE', 'DEPLACEMENT_SUSPECT', 'SORTIE_ZONE')),
  mode_declenchement TEXT NOT NULL CHECK(mode_declenchement IN ('manuel', 'automatique')),
  date_debut TEXT NOT NULL DEFAULT (datetime('now')),
  date_fin TEXT,
  statut TEXT NOT NULL DEFAULT 'active' CHECK(statut IN ('active', 'terminee', 'annulee')),
  jeton_partage TEXT UNIQUE NOT NULL
);

CREATE TABLE IF NOT EXISTS position_gps (
  id TEXT PRIMARY KEY,
  alerte_id TEXT REFERENCES alerte(id) ON DELETE CASCADE,
  tracker_id TEXT REFERENCES tracker_objet(id),
  latitude REAL NOT NULL,
  longitude REAL NOT NULL,
  precision_m REAL,
  horodatage TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS chiffrement (
  id TEXT PRIMARY KEY,
  algorithme TEXT NOT NULL DEFAULT 'AES-256-GCM',
  longueur_cle INTEGER NOT NULL DEFAULT 256,
  vecteur_init TEXT NOT NULL,
  cle_enveloppee TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS preuve (
  id TEXT PRIMARY KEY,
  alerte_id TEXT NOT NULL REFERENCES alerte(id) ON DELETE CASCADE,
  type TEXT NOT NULL DEFAULT 'audio',
  chemin_stockage TEXT NOT NULL,
  taille INTEGER,
  hash_integrite TEXT NOT NULL,
  est_chiffre INTEGER NOT NULL DEFAULT 1,
  chiffrement_id TEXT REFERENCES chiffrement(id),
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS notification (
  id TEXT PRIMARY KEY,
  alerte_id TEXT NOT NULL REFERENCES alerte(id) ON DELETE CASCADE,
  contact_id TEXT NOT NULL REFERENCES contact_confiance(id),
  type TEXT NOT NULL,
  canal TEXT NOT NULL CHECK(canal IN ('socket', 'sms', 'push_local')),
  statut TEXT NOT NULL DEFAULT 'envoyee' CHECK(statut IN ('envoyee', 'echouee', 'accusee')),
  horodatage TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS demande_autorite (
  id TEXT PRIMARY KEY,
  alerte_id TEXT NOT NULL REFERENCES alerte(id),
  autorite_id TEXT NOT NULL REFERENCES utilisateur(id),
  motif TEXT NOT NULL,
  numero_dossier TEXT NOT NULL,
  statut TEXT NOT NULL DEFAULT 'en_attente' CHECK(statut IN ('en_attente', 'approuvee', 'refusee')),
  expire_le TEXT NOT NULL,
  cree_le TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS journal_audit (
  id TEXT PRIMARY KEY,
  utilisateur_id TEXT NOT NULL,
  action TEXT NOT NULL,
  ressource_type TEXT NOT NULL,
  ressource_id TEXT NOT NULL,
  details TEXT,
  ip TEXT,
  horodatage TEXT NOT NULL DEFAULT (datetime('now'))
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_utilisateur_email ON utilisateur(email);
CREATE INDEX IF NOT EXISTS idx_refresh_token_utilisateur ON refresh_token(utilisateur_id);
CREATE INDEX IF NOT EXISTS idx_contact_concerne ON contact_confiance(concerne_id);
CREATE INDEX IF NOT EXISTS idx_tracker_concerne ON tracker_objet(concerne_id);
CREATE INDEX IF NOT EXISTS idx_alerte_concerne ON alerte(concerne_id);
CREATE INDEX IF NOT EXISTS idx_alerte_jeton ON alerte(jeton_partage);
CREATE INDEX IF NOT EXISTS idx_position_alerte ON position_gps(alerte_id);
CREATE INDEX IF NOT EXISTS idx_position_tracker ON position_gps(tracker_id);
CREATE INDEX IF NOT EXISTS idx_preuve_alerte ON preuve(alerte_id);
CREATE INDEX IF NOT EXISTS idx_notification_alerte ON notification(alerte_id);
CREATE INDEX IF NOT EXISTS idx_demande_alerte ON demande_autorite(alerte_id);
CREATE INDEX IF NOT EXISTS idx_journal_utilisateur ON journal_audit(utilisateur_id);
CREATE INDEX IF NOT EXISTS idx_code_otp_email ON code_otp(email);
