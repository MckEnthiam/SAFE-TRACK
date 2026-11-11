import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import request from 'supertest';
import { app } from '../src/index.js';
import { setupTestDatabase, cleanupTestDatabase, createTestUser } from './helpers.js';

describe('Trackers API & Geofencing', () => {
  beforeEach(() => {
    setupTestDatabase();
  });

  afterEach(() => {
    cleanupTestDatabase();
  });

  it('8. Tracker zone violation detection & tracker lifecycle', async () => {
    const user = await createTestUser({ email: 'tracker.owner@safetrack.local' });

    // 1. Create tracker
    const createRes = await request(app)
      .post('/api/trackers')
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        nom: 'Mon Vélo Électrique',
        type_signal: 'gps',
        rayon_zone_m: 50,
        ancre_latitude: 48.8566,
        ancre_longitude: 2.3522,
      })
      .expect(201);

    const trackerId = createRes.body.id;
    expect(trackerId).toBeDefined();
    expect(createRes.body.arme).toBe(0);

    // 2. Arm the tracker
    const armRes = await request(app)
      .post(`/api/trackers/${trackerId}/arm`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({ armer: true })
      .expect(200);

    expect(armRes.body.arme).toBe(1);

    // 3. Post position INSIDE the zone (~10 meters away)
    // 0.0001 deg latitude is roughly 11.1 meters
    const inZoneRes = await request(app)
      .post(`/api/trackers/${trackerId}/position`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        latitude: 48.85665,
        longitude: 2.3522,
      })
      .expect(200);

    expect(inZoneRes.body.outOfZone).toBe(false);
    expect(inZoneRes.body.distance).toBeLessThan(50);

    // 4. Post position OUTSIDE the zone (~500 meters away)
    const outZoneRes = await request(app)
      .post(`/api/trackers/${trackerId}/position`)
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        latitude: 48.8610,
        longitude: 2.3522,
      })
      .expect(200);

    expect(outZoneRes.body.outOfZone).toBe(true);
    expect(outZoneRes.body.distance).toBeGreaterThan(50);

    // 5. Check trajet history
    const trajetRes = await request(app)
      .get(`/api/trackers/${trackerId}/trajet`)
      .set('Authorization', `Bearer ${user.token}`)
      .expect(200);

    expect(Array.isArray(trajetRes.body)).toBe(true);
    expect(trajetRes.body.length).toBe(2);
  });

  it('ensures isolation of tracker access between different users', async () => {
    const userA = await createTestUser({ email: 'userA@safetrack.local' });
    const userB = await createTestUser({ email: 'userB@safetrack.local' });

    const createRes = await request(app)
      .post('/api/trackers')
      .set('Authorization', `Bearer ${userA.token}`)
      .send({ nom: 'Sac à dos' })
      .expect(201);

    const trackerId = createRes.body.id;

    // User B attempts to access User A's tracker -> 404
    await request(app)
      .get(`/api/trackers/${trackerId}`)
      .set('Authorization', `Bearer ${userB.token}`)
      .expect(404);

    await request(app)
      .post(`/api/trackers/${trackerId}/arm`)
      .set('Authorization', `Bearer ${userB.token}`)
      .send({ armer: true })
      .expect(404);
  });
});
