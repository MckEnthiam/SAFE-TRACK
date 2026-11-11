import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import request from 'supertest';
import { app } from '../src/index.js';
import { setupTestDatabase, cleanupTestDatabase, createTestUser } from './helpers.js';
import { getAuditLogs } from '../src/services/evidence.service.js';

describe('Authority Workflow & Evidence Access Control', () => {
  beforeEach(() => {
    setupTestDatabase();
  });

  afterEach(() => {
    cleanupTestDatabase();
  });

  it('7. Authority workflow: request → approve → access evidence → audit log', async () => {
    const citizen = await createTestUser({ email: 'citizen@safetrack.local', role: 'utilisateur' });
    const autorite = await createTestUser({ email: 'police@safetrack.local', role: 'autorite' });

    // 1. Citizen creates an alert and uploads evidence
    const alertRes = await request(app)
      .post('/api/alerts')
      .set('Authorization', `Bearer ${citizen.token}`)
      .send({ type: 'SOS', mode_declenchement: 'manuel' })
      .expect(201);

    const alertId = alertRes.body.id;

    const audioBuffer = Buffer.from('CRITICAL AUDIO EVIDENCE FOR INVESTIGATION');
    const evidenceRes = await request(app)
      .post(`/api/alerts/${alertId}/evidence`)
      .set('Authorization', `Bearer ${citizen.token}`)
      .attach('file', audioBuffer, 'evidence.wav')
      .expect(201);

    const evidenceId = evidenceRes.body.id;

    // 2. Citizen tries to access authority endpoint -> 403 Forbidden
    await request(app)
      .post('/api/authority/requests')
      .set('Authorization', `Bearer ${citizen.token}`)
      .send({
        alerte_id: alertId,
        motif: 'Tentative illégitime',
        numero_dossier: 'DOSSIER-000',
      })
      .expect(403);

    // 3. Authority attempts to access evidence before approval -> 403 Forbidden
    await request(app)
      .get(`/api/authority/evidence/${evidenceId}`)
      .set('Authorization', `Bearer ${autorite.token}`)
      .expect(403);

    // 4. Authority submits requisition request
    const reqRes = await request(app)
      .post('/api/authority/requests')
      .set('Authorization', `Bearer ${autorite.token}`)
      .send({
        alerte_id: alertId,
        motif: 'Enquête judiciaire en cours - réquisition légale',
        numero_dossier: 'PROC-2026-9988',
      })
      .expect(201);

    const requestId = reqRes.body.id;
    expect(reqRes.body.statut).toBe('en_attente');

    // 5. Citizen checks incoming authority requests
    const pendingRes = await request(app)
      .get('/api/me/authority-requests')
      .set('Authorization', `Bearer ${citizen.token}`)
      .expect(200);

    expect(pendingRes.body.length).toBeGreaterThanOrEqual(1);

    // 6. Citizen approves the request
    const approveRes = await request(app)
      .post(`/api/me/authority-requests/${requestId}/approve`)
      .set('Authorization', `Bearer ${citizen.token}`)
      .expect(200);

    expect(approveRes.body.statut).toBe('approuvee');

    // 7. Authority accesses evidence now that it is approved
    const accessRes = await request(app)
      .get(`/api/authority/evidence/${evidenceId}`)
      .set('Authorization', `Bearer ${autorite.token}`)
      .expect(200);

    expect(accessRes.body.id).toBe(evidenceId);
    expect(accessRes.body.hash_integrite).toBeDefined();

    // 8. Verify audit log entry was created
    const logs = getAuditLogs('preuve', evidenceId);
    expect(logs.length).toBeGreaterThanOrEqual(1);
    expect((logs[0] as any).utilisateur_id).toBe(autorite.id);
    expect((logs[0] as any).action).toBe('access_evidence');
  });
});
