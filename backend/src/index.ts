import 'dotenv/config';
import express from 'express';
import { createServer } from 'node:http';
import helmet from 'helmet';
import cors from 'cors';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { config } from './config/index.js';
import { getDb } from './db/database.js';
import { runMigrations } from './db/migrations.js';
import { initMailProvider } from './services/mail.service.js';
import { initSocketIO } from './sockets/index.js';
import { errorHandler } from './middleware/errorHandler.js';
import { generalLimiter } from './middleware/rateLimiter.js';

import authRouter from './routes/auth.js';
import meRouter from './routes/me.js';
import contactsRouter, { invitationsRouter } from './routes/contacts.js';
import alertsRouter from './routes/alerts.js';
import trackersRouter from './routes/trackers.js';
import authorityRouter from './routes/authority.js';
import sharedRouter from './routes/shared.js';
import healthRouter from './routes/health.js';
import legalRouter from './routes/legal.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

const app = express();
const httpServer = createServer(app);

// Security middleware
app.use(helmet({
  contentSecurityPolicy: {
    directives: {
      defaultSrc: ["'self'"],
      scriptSrc: ["'self'", "'unsafe-inline'", 'cdnjs.cloudflare.com', 'unpkg.com'],
      styleSrc: ["'self'", "'unsafe-inline'", 'cdnjs.cloudflare.com', 'unpkg.com'],
      imgSrc: ["'self'", 'data:', '*.openstreetmap.org', '*.tile.openstreetmap.org'],
      connectSrc: ["'self'", 'ws:', 'wss:'],
    },
  },
}));

app.use(cors({
  origin: config.isDev ? '*' : config.corsOrigin,
  credentials: true,
}));

app.use(express.json({ limit: '10mb' }));
app.use(express.urlencoded({ extended: true }));

// Static files
const publicDir = path.resolve(__dirname, '../public');
app.use(express.static(publicDir));

// Rate limiting
app.use('/api', generalLimiter);

// API Routes
app.use('/api/auth', authRouter);
app.use('/api/me', meRouter);
app.use('/api/contacts', contactsRouter);
app.use('/api/invitations', invitationsRouter);
app.use('/api/alerts', alertsRouter);
app.use('/api/trackers', trackersRouter);
app.use('/api/authority', authorityRouter);
app.use('/api/shared', sharedRouter);
app.use('/api/health', healthRouter);
app.use('/api/legal', legalRouter);

// Public tracking route (outside /api)
app.use('/t', sharedRouter);

// Error handler (must be last)
app.use(errorHandler as any);

async function start() {
  // Initialize database
  const db = getDb();
  runMigrations(db);

  // Initialize mail provider
  await initMailProvider();

  // Initialize Socket.IO
  initSocketIO(httpServer);

  httpServer.listen(config.port, '0.0.0.0', () => {
    console.log(`SafeTrack backend running on port ${config.port} (${config.nodeEnv})`);
  });
}

export { app, httpServer };

// Only start if this is the main module
if (process.env.VITEST !== 'true') {
  start().catch(err => {
    console.error('Failed to start server:', err);
    process.exit(1);
  });
}
