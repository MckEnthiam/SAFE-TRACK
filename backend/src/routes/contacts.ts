import { Router } from 'express';
import { z } from 'zod';
import { authenticate } from '../middleware/auth.js';
import { validate } from '../middleware/validate.js';
import {
  getContacts, getContact, createContact, updateContact,
  deleteContact, createInvitation, acceptInvitation, revokeContact
} from '../services/contact.service.js';

const router = Router();

router.use(authenticate);

const createContactSchema = z.object({
  nom: z.string().min(1).max(100),
  telephone: z.string().min(1),
}).strict();

const updateContactSchema = z.object({
  nom: z.string().min(1).max(100).optional(),
  telephone: z.string().min(1).optional(),
  recoit_alertes: z.number().int().min(0).max(1).optional(),
  voit_position: z.number().int().min(0).max(1).optional(),
  voit_preuves: z.number().int().min(0).max(1).optional(),
}).strict();

router.get('/', async (req, res, next) => {
  try {
    const contacts = getContacts(req.user!.userId);
    res.json(contacts);
  } catch (err) {
    next(err);
  }
});

router.get('/:id', async (req, res, next) => {
  try {
    const contact = getContact(req.user!.userId, req.params.id);
    if (!contact) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Contact non trouvé' } });
    }
    res.json(contact);
  } catch (err) {
    next(err);
  }
});

router.post('/', validate(createContactSchema), async (req, res, next) => {
  try {
    const contact = createContact(req.user!.userId, req.body);
    res.status(201).json(contact);
  } catch (err) {
    next(err);
  }
});

router.patch('/:id', validate(updateContactSchema), async (req, res, next) => {
  try {
    const contact = updateContact(req.user!.userId, req.params.id, req.body);
    if (!contact) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Contact non trouvé' } });
    }
    res.json(contact);
  } catch (err) {
    next(err);
  }
});

router.delete('/:id', async (req, res, next) => {
  try {
    const deleted = deleteContact(req.user!.userId, req.params.id);
    if (!deleted) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Contact non trouvé' } });
    }
    res.status(204).send();
  } catch (err) {
    next(err);
  }
});

router.post('/:id/invite', async (req, res, next) => {
  try {
    const invitation = createInvitation(req.user!.userId, req.params.id);
    if (!invitation) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Contact non trouvé' } });
    }
    res.status(201).json(invitation);
  } catch (err) {
    next(err);
  }
});

router.post('/:id/revoke', async (req, res, next) => {
  try {
    const contact = revokeContact(req.user!.userId, req.params.id);
    if (!contact) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Contact non trouvé' } });
    }

    // Emit via socket
    const { getIo } = await import('../sockets/index.js');
    const io = getIo();
    if (io) {
      io.to(`user:${contact.contact_utilisateur_id}`).emit('contact:revoked', { contactId: req.params.id });
    }

    res.json(contact);
  } catch (err) {
    next(err);
  }
});

// Invitation acceptance (no auth required for the person accepting)
const invitationsRouter = Router();

invitationsRouter.post('/:token/accept', authenticate, async (req, res, next) => {
  try {
    const contact = acceptInvitation(req.params.token, req.user!.userId);
    if (!contact) {
      return res.status(404).json({ error: { code: 'NOT_FOUND', message: 'Invitation non trouvée ou expirée' } });
    }
    res.json(contact);
  } catch (err) {
    next(err);
  }
});

export { invitationsRouter };
export default router;
