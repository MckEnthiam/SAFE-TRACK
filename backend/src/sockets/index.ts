import { Server as HttpServer } from 'node:http';
import { Server as SocketIOServer, Socket } from 'socket.io';
import { verifyToken } from '../utils/jwt.js';

let io: SocketIOServer | null = null;

export function getIo(): SocketIOServer | null {
  return io;
}

export function initSocketIO(httpServer: HttpServer): SocketIOServer {
  io = new SocketIOServer(httpServer, {
    cors: {
      origin: '*',
      methods: ['GET', 'POST'],
    },
  });

  // JWT auth middleware
  io.use((socket: Socket, next: (err?: Error) => void) => {
    const token = socket.handshake.auth?.token || socket.handshake.headers?.authorization?.replace('Bearer ', '');
    if (!token) {
      return next(new Error('Authentication required'));
    }
    try {
      const payload = verifyToken(token);
      (socket as any).user = payload;
      next();
    } catch {
      next(new Error('Invalid token'));
    }
  });

  io.on('connection', (socket: Socket) => {
    const user = (socket as any).user;
    if (!user) return;

    // Auto-join user room
    socket.join(`user:${user.userId}`);

    // Handle room subscriptions
    socket.on('subscribe:alert', (alertId: string) => {
      if (user && alertId) {
        socket.join(`alert:${alertId}`);
      }
    });

    socket.on('subscribe:tracker', (trackerId: string) => {
      if (user && trackerId) {
        socket.join(`tracker:${trackerId}`);
      }
    });

    socket.on('unsubscribe:alert', (alertId: string) => {
      socket.leave(`alert:${alertId}`);
    });

    socket.on('unsubscribe:tracker', (trackerId: string) => {
      socket.leave(`tracker:${trackerId}`);
    });

    socket.on('disconnect', () => {
      // cleanup if needed
    });
  });

  return io;
}
