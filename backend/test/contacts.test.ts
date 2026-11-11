import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import request from 'supertest';
import { app } from '../src/index.js';
import { setupTestDatabase, cleanupTestDatabase, createTestUser } from './helpers.js';

describe('Contacts & Invitations API', () => {
  beforeEach(() => {
    setupTestDatabase();
  });

  afterEach(() => {
    cleanupTestDatabase();
  });

  it('handles contact lifecycle: create → invite → accept → update → revoke → delete', async () => {
    const alice = await createTestUser({ email: 'alice.contacts@safetrack.local' });
    const bob = await createTestUser({ email: 'bob.contacts@safetrack.local' });

    // 1. Alice creates Bob as a contact
    const createRes = await request(app)
      .post('/api/contacts')
      .set('Authorization', `Bearer ${alice.token}`)
      .send({
        nom: 'Bob Dupont',
        telephone: '+33698765432',
      })
      .expect(201);

    const contactId = createRes.body.id;
    expect(contactId).toBeDefined();
    expect(createRes.body.statut).toBe('en_attente');

    // 2. Alice generates an invitation token for Bob
    const inviteRes = await request(app)
      .post(`/api/contacts/${contactId}/invite`)
      .set('Authorization', `Bearer ${alice.token}`)
      .expect(201);

    const inviteToken = inviteRes.body.token;
    expect(inviteToken).toBeDefined();

    // 3. Bob accepts the invitation
    const acceptRes = await request(app)
      .post(`/api/invitations/${inviteToken}/accept`)
      .set('Authorization', `Bearer ${bob.token}`)
      .expect(200);

    expect(acceptRes.body.statut).toBe('actif');
    expect(acceptRes.body.contact_utilisateur_id).toBe(bob.id);

    // 4. Update contact settings
    const updateRes = await request(app)
      .patch(`/api/contacts/${contactId}`)
      .set('Authorization', `Bearer ${alice.token}`)
      .send({
        voit_preuves: 1,
      })
      .expect(200);

    expect(updateRes.body.voit_preuves).toBe(1);

    // 5. Revoke contact
    const revokeRes = await request(app)
      .post(`/api/contacts/${contactId}/revoke`)
      .set('Authorization', `Bearer ${alice.token}`)
      .expect(200);

    expect(revokeRes.body.statut).toBe('revoque');

    // 6. Delete contact
    await request(app)
      .delete(`/api/contacts/${contactId}`)
      .set('Authorization', `Bearer ${alice.token}`)
      .expect(204);

    // Getting deleted contact should return 404
    await request(app)
      .get(`/api/contacts/${contactId}`)
      .set('Authorization', `Bearer ${alice.token}`)
      .expect(404);
  });

  it('prevents user from accessing contacts of other users (returns 404)', async () => {
    const alice = await createTestUser({ email: 'alice.priv@safetrack.local' });
    const mallory = await createTestUser({ email: 'mallory.priv@safetrack.local' });

    const createRes = await request(app)
      .post('/api/contacts')
      .set('Authorization', `Bearer ${alice.token}`)
      .send({ nom: 'Contact Secret', telephone: '+33600112233' })
      .expect(201);

    const contactId = createRes.body.id;

    await request(app)
      .get(`/api/contacts/${contactId}`)
      .set('Authorization', `Bearer ${mallory.token}`)
      .expect(404);

    await request(app)
      .delete(`/api/contacts/${contactId}`)
      .set('Authorization', `Bearer ${mallory.token}`)
      .expect(404);
  });
});
