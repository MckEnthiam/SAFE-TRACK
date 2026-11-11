import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import request from 'supertest';
import { app } from '../src/index.js';
import { setupTestDatabase, cleanupTestDatabase, createTestUser } from './helpers.js';

describe('Alerts Lifecycle & Access Control', () => {
  beforeEach(() => {
    setupTestDatabase();
  });

  afterEach(() => {
    cleanupTestDatabase();
  });

  it('5. Alert lifecycle: create → positions → evidence → end', async () => {
    const user = await createTestUser({ email: 'alice@safetrack.local' });

    // 1. Create alert
    const createRes = await request(app)
      .post('/api/alerts')
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        type: 'SOS',
        mode_declenchement: 'manuel',
      })
      .expect(201);

    const alertId = createRes.body.id;
    expect(alertId).toBeDefined();
    expect(createRes.body.statut).toBe('active');
    expect(createRes.body.jeton_partage).toBeDefined();

    // 2. Add GPS positions
    const posRes = await request(app)
      .post(`/api/alerts/${alertId}/positions`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        positions: [
          { latitude: 48.8566, longitude: 2.3522, precision_m: 5 },
          { latitude: 48.8570, longitude: 2.3530, precision_m: 4 },
        ],
      })
      .expect(200);

    expect(posRes.body.added).toBe(2);

    // 3. Upload evidence (audio file)
    const audioBuffer = Buffer.from('FAKE AUDIO CONTENT WAV DATA STREAM', 'utf-8');
    const evidenceRes = await request(app)
      .post(`/api/alerts/${alertId}/evidence`)
      .set('Authorization', `Bearer ${user.token}`)
      .attach('file', audioBuffer, 'recording.wav')
      .expect(201);

    expect(evidenceRes.body).toHaveProperty('id');
    expect(evidenceRes.body.est_chiffre).toBe(1);
    expect(evidenceRes.body.hash_integrite).toBeDefined();

    // 4. Download dossier ZIP
    const dossierRes = await request(app)
      .get(`/api/alerts/${alertId}/dossier`)
      .set('Authorization', `Bearer ${user.token}`)
      .expect(200);

    expect(dossierRes.headers['content-type']).toContain('application/zip');

    // 5. End alert with password
    const endRes = await request(app)
      .post(`/api/alerts/${alertId}/end`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        mot_de_passe: user.password,
      })
      .expect(200);

    expect(endRes.body.statut).toBe('terminee');
    expect(endRes.body.date_fin).toBeDefined();

    // 6. After alert ended, adding positions should fail
    await request(app)
      .post(`/api/alerts/${alertId}/positions`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        positions: [{ latitude: 48.8580, longitude: 2.3540 }],
      })
      .expect(400);
  });

  it('3. Access control: user cannot read or tamper with another user\'s alert (returns 404)', async () => {
    const alice = await createTestUser({ email: 'alice.isolation@safetrack.local' });
    const mallory = await createTestUser({ email: 'mallory@safetrack.local' });

    // Alice creates an alert
    const createRes = await request(app)
      .post('/api/alerts')
      .set('Authorization', `Bearer ${alice.token}`)
      .send({
        type: 'SOS',
        mode_declenchement: 'manuel',
      })
      .expect(201);

    const alertId = createRes.body.id;

    // Mallory tries to get Alice's alert -> should return 404 (not 403, for obscurity)
    const getRes = await request(app)
      .get(`/api/alerts/${alertId}`)
      .set('Authorization', `Bearer ${mallory.token}`)
      .expect(404);

    expect(getRes.body.error.code).toBe('NOT_FOUND');

    // Mallory tries to end Alice's alert -> should return 404
    await request(app)
      .post(`/api/alerts/${alertId}/end`)
      .set('Authorization', `Bearer ${mallory.token}`)
      .send({ mot_de_passe: mallory.password })
      .expect(404);

    // Mallory tries to add positions to Alice's alert -> should return 404
    await request(app)
      .post(`/api/alerts/${alertId}/positions`)
      .set('Authorization', `Bearer ${mallory.token}`)
      .send({
        positions: [{ latitude: 48.8580, longitude: 2.3540 }],
      })
      .expect(404);
  });
});
