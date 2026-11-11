import { Router } from 'express';
import { z } from 'zod';
import { authenticate } from '../middleware/auth.js';
import { validate } from '../middleware/validate.js';
import { getDb } from '../db/database.js';
import { hashPassword, verifyPassword } from '../utils/crypto.js';
import { createOtp } from '../services/otp.service.js';
import {
  getUserAuthorityRequests,
  approveRequest,
  denyRequest
} from '../services/evidence.service.js';

const router = Router();

router.use(authenticate);

router.get('/', async (req, res, next) => {
  try {
    const db = getDb();
    const user = db.prepare(`
      SELECT id, nom, email, telephone, deux_facteurs_actif, role, email_verifie,
             consentement_localisation, consentement_micro, date_consentement, cree_le
      FROM utilisateur WHERE id = ?
    `).get(req.user!.userId) as any;

    if (!user) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Utilisateur non trouvé' } });
    }

    res.json(user);
  } catch (err) {
    next(err);
  }
});

const updateProfileSchema = z.object({
  nom: z.string().min(1).max(100).optional(),
  telephone: z.string().optional(),
}).strict();

router.patch('/', validate(updateProfileSchema), async (req, res, next) => {
  try {
    const db = getDb();
    const { nom, telephone } = req.body;
    const fields: string[] = [];
    const values: any[] = [];

    if (nom !== undefined) { fields.push('nom = ?'); values.push(nom); }
    if (telephone !== undefined) { fields.push('telephone = ?'); values.push(telephone); }

    if (fields.length > 0) {
      values.push(req.user!.userId);
      db.prepare(`UPDATE utilisateur SET ${fields.join(', ')} WHERE id = ?`).run(...values);
    }

    const user = db.prepare(`
      SELECT id, nom, email, telephone, deux_facteurs_actif, role, email_verifie, cree_le
      FROM utilisateur WHERE id = ?
    `).get(req.user!.userId);

    res.json(user);
  } catch (err) {
    next(err);
  }
});

const toggle2FASchema = z.object({
  activer: z.boolean(),
  mot_de_passe: z.string().min(1),
}).strict();

router.post('/2fa', validate(toggle2FASchema), async (req, res, next) => {
  try {
    const db = getDb();
    const user = db.prepare('SELECT mot_de_passe_hash FROM utilisateur WHERE id = ?').get(req.user!.userId) as any;

    if (!user) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Utilisateur non trouvé' } });
    }

    const valid = await verifyPassword(req.body.mot_de_passe, user.mot_de_passe_hash);
    if (!valid) {
      return res.status(401).json({ error: { code: 'INVALID_PASSWORD', message: 'Mot de passe incorrect' } });
    }

    db.prepare('UPDATE utilisateur SET deux_facteurs_actif = ? WHERE id = ?')
      .run(req.body.activer ? 1 : 0, req.user!.userId);

    res.json({ deux_facteurs_actif: req.body.activer });
  } catch (err) {
    next(err);
  }
});

const deleteAccountSchema = z.object({
  mot_de_passe: z.string().min(1),
}).strict();

router.delete('/', validate(deleteAccountSchema), async (req, res, next) => {
  try {
    const db = getDb();
    const user = db.prepare('SELECT mot_de_passe_hash FROM utilisateur WHERE id = ?').get(req.user!.userId) as any;

    if (!user) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Utilisateur non trouvé' } });
    }

    const valid = await verifyPassword(req.body.mot_de_passe, user.mot_de_passe_hash);
    if (!valid) {
      return res.status(401).json({ error: { code: 'INVALID_PASSWORD', message: 'Mot de passe incorrect' } });
    }

    db.prepare('DELETE FROM utilisateur WHERE id = ?').run(req.user!.userId);
    res.status(204).send();
  } catch (err) {
    next(err);
  }
});

router.get('/authority-requests', async (req, res, next) => {
  try {
    const requests = getUserAuthorityRequests(req.user!.userId);
    res.json(requests);
  } catch (err) {
    next(err);
  }
});

router.post('/authority-requests/:id/approve', async (req, res, next) => {
  try {
    const request = approveRequest(req.params.id, req.user!.userId);
    if (!request) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Demande non trouvée' } });
    }
    res.json(request);
  } catch (err) {
    next(err);
  }
});

router.post('/authority-requests/:id/deny', async (req, res, next) => {
  try {
    const request = denyRequest(req.params.id, req.user!.userId);
    if (!request) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Demande non trouvée' } });
    }
    res.json(request);
  } catch (err) {
    next(err);
  }
});

export default router;
