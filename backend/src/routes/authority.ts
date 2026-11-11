import { Router } from 'express';
import { z } from 'zod';
import { authenticate, requireRole } from '../middleware/auth.js';
import { validate } from '../middleware/validate.js';
import {
  createAuthorityRequest,
  getAuthorityRequests,
  getApprovedRequest,
  logAudit
} from '../services/evidence.service.js';
import { getEvidence } from '../services/alert.service.js';
import { decryptEvidence } from '../services/evidence.service.js';
import { getStorageProvider } from '../services/storage.service.js';

const router = Router();

router.use(authenticate);

const createRequestSchema = z.object({
  alerte_id: z.string().uuid(),
  motif: z.string().min(1).max(1000),
  numero_dossier: z.string().min(1).max(100),
}).strict();

router.post('/requests', requireRole('autorite'), validate(createRequestSchema), async (req, res, next) => {
  try {
    const request = createAuthorityRequest(
      req.user!.userId,
      req.body.alerte_id,
      req.body.motif,
      req.body.numero_dossier
    );
    res.status(201).json(request);
  } catch (err) {
    next(err);
  }
});

router.get('/requests', requireRole('autorite'), async (req, res, next) => {
  try {
    const requests = getAuthorityRequests(req.user!.userId);
    res.json(requests);
  } catch (err) {
    next(err);
  }
});

router.get('/evidence/:id', requireRole('autorite'), async (req, res, next) => {
  try {
    const evidence = getEvidence(req.params.id) as any;
    if (!evidence) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Preuve non trouvée' } });
    }

    // Check approved request for the alert
    const db = (await import('../db/database.js')).getDb();
    const request = db.prepare(`
      SELECT * FROM demande_autorite
      WHERE alerte_id = ? AND autorite_id = ? AND statut = 'approuvee' AND expire_le > datetime('now')
    `).get(evidence.alerte_id, req.user!.userId);

    if (!request) {
      return res.status(403).json({ error: { code: 'FORBIDDEN', message: 'Accès non autorisé à cette preuve' } });
    }

    // Log in audit
    logAudit(
      req.user!.userId,
      'access_evidence',
      'preuve',
      req.params.id,
      `Autorité accès preuve`,
      req.ip
    );

    // Return evidence metadata (not the file content itself for safety)
    res.json({ id: evidence.id, alerte_id: evidence.alerte_id, type: evidence.type, taille: evidence.taille, hash_integrite: evidence.hash_integrite, cree_le: evidence.cree_le });
  } catch (err) {
    next(err);
  }
});

export default router;
