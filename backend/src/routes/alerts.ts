import { Router } from 'express';
import { z } from 'zod';
import { authenticate } from '../middleware/auth.js';
import { validate } from '../middleware/validate.js';
import { upload } from '../middleware/upload.js';
import { verifyPassword } from '../utils/crypto.js';
import { getDb } from '../db/database.js';
import archiver from 'archiver';
import {
  createAlert, getUserAlerts, getAlert, addPositions,
  addEvidence, endAlert, getPositions, getEvidences
} from '../services/alert.service.js';

const router = Router();

router.use(authenticate);

const createAlertSchema = z.object({
  type: z.enum(['SOS', 'CHUTE', 'IMMOBILITE', 'DEPLACEMENT_SUSPECT', 'SORTIE_ZONE']),
  mode_declenchement: z.enum(['manuel', 'automatique']),
  tracker_id: z.string().uuid().optional(),
}).strict();

const positionsSchema = z.object({
  positions: z.array(z.object({
    latitude: z.number().min(-90).max(90),
    longitude: z.number().min(-180).max(180),
    precision_m: z.number().positive().optional(),
    horodatage: z.string().optional(),
  })).min(1),
});

const endAlertSchema = z.object({
  mot_de_passe: z.string().min(1),
}).strict();

router.post('/', validate(createAlertSchema), async (req, res, next) => {
  try {
    const alert = createAlert(req.user!.userId, req.body);

    // Emit via socket
    const { getIo } = await import('../sockets/index.js');
    const io = getIo();
    if (io) {
      io.to(`user:${req.user!.userId}`).emit('alert:started', alert);
    }

    res.status(201).json(alert);
  } catch (err) {
    next(err);
  }
});

router.get('/', async (req, res, next) => {
  try {
    const filters = {
      statut: req.query.statut as string | undefined,
      type: req.query.type as string | undefined,
    };
    const alerts = getUserAlerts(req.user!.userId, filters);
    res.json(alerts);
  } catch (err) {
    next(err);
  }
});

router.get('/:id', async (req, res, next) => {
  try {
    const alert = getAlert(req.params.id, req.user!.userId);
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }
    res.json(alert);
  } catch (err) {
    next(err);
  }
});

router.post('/:id/positions', validate(positionsSchema), async (req, res, next) => {
  try {
    const alert = getAlert(req.params.id, req.user!.userId) as any;
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    if (alert.statut !== 'active') {
      return res.status(400).json({ error: { code: 'ALERT_NOT_ACTIVE', message: 'Cette alerte n\'est plus active' } });
    }

    const count = addPositions(req.params.id, req.body.positions);

    // Emit latest position
    const { getIo } = await import('../sockets/index.js');
    const io = getIo();
    if (io) {
      const latestPos = req.body.positions[req.body.positions.length - 1];
      io.to(`alert:${req.params.id}`).emit('position:update', { alertId: req.params.id, ...latestPos });
    }

    res.json({ added: count });
  } catch (err) {
    next(err);
  }
});

router.post('/:id/evidence', upload.single('file'), async (req, res, next) => {
  try {
    const alert = getAlert(req.params.id, req.user!.userId) as any;
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    if (!req.file) {
      return res.status(400).json({ error: { code: 'NO_FILE', message: 'Aucun fichier fourni' } });
    }

    const evidence = await addEvidence(req.params.id, req.file.buffer, req.file.mimetype);
    res.status(201).json(evidence);
  } catch (err) {
    next(err);
  }
});

router.post('/:id/end', validate(endAlertSchema), async (req, res, next) => {
  try {
    const alert = getAlert(req.params.id, req.user!.userId) as any;
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    const db = getDb();
    const user = db.prepare('SELECT mot_de_passe_hash FROM utilisateur WHERE id = ?').get(req.user!.userId) as any;
    const valid = await verifyPassword(req.body.mot_de_passe, user.mot_de_passe_hash);
    if (!valid) {
      return res.status(401).json({ error: { code: 'INVALID_PASSWORD', message: 'Mot de passe incorrect' } });
    }

    const updated = endAlert(req.params.id);

    const { getIo } = await import('../sockets/index.js');
    const io = getIo();
    if (io) {
      io.to(`alert:${req.params.id}`).emit('alert:ended', { alertId: req.params.id });
    }

    res.json(updated);
  } catch (err) {
    next(err);
  }
});

router.get('/:id/dossier', async (req, res, next) => {
  try {
    const alert = getAlert(req.params.id, req.user!.userId) as any;
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    const positions = getPositions(req.params.id);
    const evidences = getEvidences(req.params.id);

    res.setHeader('Content-Type', 'application/zip');
    res.setHeader('Content-Disposition', `attachment; filename="dossier-${req.params.id}.zip"`);

    const archive = archiver('zip', { zlib: { level: 9 } });
    archive.pipe(res);

    // Add alert info
    archive.append(JSON.stringify({ alert, positions, evidences }, null, 2), { name: 'alerte.json' });

    archive.finalize();
  } catch (err) {
    next(err);
  }
});

export default router;
