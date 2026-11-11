import { Router } from 'express';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const publicDir = path.resolve(__dirname, '../../public');

const router = Router();

router.get('/cgu', (_req, res) => {
  res.sendFile(path.join(publicDir, 'legal-cgu.html'));
});

router.get('/confidentialite', (_req, res) => {
  res.sendFile(path.join(publicDir, 'legal-confidentialite.html'));
});

export default router;
