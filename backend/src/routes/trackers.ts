import { Router } from 'express';
import { z } from 'zod';
import { authenticate } from '../middleware/auth.js';
import { validate } from '../middleware/validate.js';
import {
  createTracker, getUserTrackers, getTracker, updateTracker,
  deleteTracker, armTracker, updateTrackerPosition, getTrackerTrajet
} from '../services/tracker.service.js';

const router = Router();

router.use(authenticate);

const createTrackerSchema = z.object({
  nom: z.string().min(1).max(100),
  type_signal: z.enum(['gps', 'bluetooth', 'telephone']).optional(),
  rayon_zone_m: z.number().positive().optional(),
  ancre_latitude: z.number().min(-90).max(90).optional(),
  ancre_longitude: z.number().min(-180).max(180).optional(),
}).strict();

const updateTrackerSchema = z.object({
  nom: z.string().min(1).max(100).optional(),
  type_signal: z.enum(['gps', 'bluetooth', 'telephone']).optional(),
  statut: z.enum(['actif', 'inactif']).optional(),
  rayon_zone_m: z.number().positive().optional(),
  ancre_latitude: z.number().min(-90).max(90).optional(),
  ancre_longitude: z.number().min(-180).max(180).optional(),
}).strict();

const armSchema = z.object({
  armer: z.boolean(),
  ancre_latitude: z.number().min(-90).max(90).optional(),
  ancre_longitude: z.number().min(-180).max(180).optional(),
}).strict();

const positionSchema = z.object({
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
}).strict();

router.get('/', async (req, res, next) => {
  try {
    const trackers = getUserTrackers(req.user!.userId);
    res.json(trackers);
  } catch (err) {
    next(err);
  }
});

router.get('/:id', async (req, res, next) => {
  try {
    const tracker = getTracker(req.params.id, req.user!.userId);
    if (!tracker) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }
    res.json(tracker);
  } catch (err) {
    next(err);
  }
});

router.post('/', validate(createTrackerSchema), async (req, res, next) => {
  try {
    const tracker = createTracker(req.user!.userId, req.body);
    res.status(201).json(tracker);
  } catch (err) {
    next(err);
  }
});

router.patch('/:id', validate(updateTrackerSchema), async (req, res, next) => {
  try {
    const tracker = updateTracker(req.user!.userId, req.params.id, req.body);
    if (!tracker) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }
    res.json(tracker);
  } catch (err) {
    next(err);
  }
});

router.delete('/:id', async (req, res, next) => {
  try {
    const deleted = deleteTracker(req.user!.userId, req.params.id);
    if (!deleted) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }
    res.status(204).send();
  } catch (err) {
    next(err);
  }
});

router.post('/:id/arm', validate(armSchema), async (req, res, next) => {
  try {
    const tracker = armTracker(req.user!.userId, req.params.id, req.body.armer) as any;
    if (!tracker) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }

    // Update anchor if provided
    if (req.body.ancre_latitude !== undefined && req.body.ancre_longitude !== undefined) {
      updateTracker(req.user!.userId, req.params.id, {
        ancre_latitude: req.body.ancre_latitude,
        ancre_longitude: req.body.ancre_longitude,
      });
    }

    res.json(tracker);
  } catch (err) {
    next(err);
  }
});

router.post('/:id/position', validate(positionSchema), async (req, res, next) => {
  try {
    const result = updateTrackerPosition(
      req.user!.userId,
      req.params.id,
      req.body.latitude,
      req.body.longitude
    );

    if (!result) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }

    if (result.outOfZone) {
      const { getIo } = await import('../sockets/index.js');
      const io = getIo();
      if (io) {
        io.to(`tracker:${req.params.id}`).emit('tracker:suspicious', {
          trackerId: req.params.id,
          latitude: req.body.latitude,
          longitude: req.body.longitude,
          distance: result.distance,
        });
      }
    }

    res.json({ ...result.tracker, outOfZone: result.outOfZone, distance: result.distance });
  } catch (err) {
    next(err);
  }
});

router.get('/:id/trajet', async (req, res, next) => {
  try {
    const trajet = getTrackerTrajet(req.user!.userId, req.params.id);
    if (trajet === null) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Tracker non trouvé' } });
    }
    res.json(trajet);
  } catch (err) {
    next(err);
  }
});

export default router;
