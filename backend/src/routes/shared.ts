import { Router } from 'express';
import { z } from 'zod';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { authenticate } from '../middleware/auth.js';
import { getAlertByToken } from '../services/alert.service.js';
import { isContactOfAlert } from '../services/contact.service.js';
import { getDb } from '../db/database.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

const router = Router();

// Shared alert access - for contacts
router.get('/alerts', authenticate, async (req, res, next) => {
  try {
    const db = getDb();
    const userId = req.user!.userId;

    // Get all alerts where user is an active contact
    const alerts = db.prepare(`
      SELECT a.* FROM alerte a
      JOIN contact_confiance cc ON cc.concerne_id = a.concerne_id
      WHERE cc.contact_utilisateur_id = ? AND cc.statut = 'actif' AND cc.recoit_alertes = 1
      ORDER BY a.date_debut DESC
    `).all(userId);

    res.json(alerts);
  } catch (err) {
    next(err);
  }
});

router.get('/alerts/:id', authenticate, async (req, res, next) => {
  try {
    const userId = req.user!.userId;
    const alertId = req.params.id;

    if (!isContactOfAlert(userId, alertId)) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    const db = getDb();
    const alert = db.prepare('SELECT * FROM alerte WHERE id = ?').get(alertId);
    res.json(alert);
  } catch (err) {
    next(err);
  }
});

router.post('/alerts/:id/ack', authenticate, async (req, res, next) => {
  try {
    const userId = req.user!.userId;
    const alertId = req.params.id;

    if (!isContactOfAlert(userId, alertId)) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    // Update notification status
    const db = getDb();
    const contact = db.prepare(`
      SELECT cc.id FROM contact_confiance cc
      WHERE cc.contact_utilisateur_id = ? AND cc.statut = 'actif'
    `).get(userId) as any;

    if (contact) {
      db.prepare(`
        UPDATE notification SET statut = 'accusee'
        WHERE alerte_id = ? AND contact_id = ?
      `).run(alertId, contact.id);
    }

    res.json({ acknowledged: true });
  } catch (err) {
    next(err);
  }
});

// Public tracking page via token
router.get('/t/:jeton', async (req, res, next) => {
  try {
    const alert = getAlertByToken(req.params.jeton) as any;
    if (!alert) {
      return res.status(404).send('<h1>404 - Page non trouvée</h1>');
    }

    // Serve tracking HTML
    const publicDir = path.resolve(__dirname, '../../public');
    res.sendFile(path.join(publicDir, 'tracking.html'));
  } catch (err) {
    next(err);
  }
});

// API for the tracking page to get alert by token
router.get('/api/t/:jeton', async (req, res, next) => {
  try {
    const alert = getAlertByToken(req.params.jeton) as any;
    if (!alert) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Alerte non trouvée' } });
    }

    const db = getDb();
    const positions = db.prepare(
      'SELECT * FROM position_gps WHERE alerte_id = ? ORDER BY horodatage ASC'
    ).all(alert.id);

    res.json({ alert, positions });
  } catch (err) {
    next(err);
  }
});

export default router;
