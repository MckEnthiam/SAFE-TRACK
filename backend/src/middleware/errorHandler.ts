import { Request, Response, NextFunction } from 'express';

export interface AppError extends Error {
  statusCode?: number;
  code?: string;
}

export function errorHandler(err: AppError, _req: Request, res: Response, _next: NextFunction): void {
  // Multer file size error
  if (err.message?.includes('File too large') || (err as any).code === 'LIMIT_FILE_SIZE') {
    res.status(413).json({
      error: { code: 'FILE_TOO_LARGE', message: 'Le fichier dépasse la taille maximale de 10 Mo' },
    });
    return;
  }

  // Multer file type error
  if (err.message?.includes('Type de fichier non autorisé')) {
    res.status(400).json({
      error: { code: 'INVALID_FILE_TYPE', message: err.message },
    });
    return;
  }

  const statusCode = err.statusCode || 500;
  const code = err.code || 'INTERNAL_ERROR';
  const message = statusCode === 500 ? 'Erreur interne du serveur' : err.message;

  if (statusCode === 500) {
    console.error('Internal error:', err);
  }

  res.status(statusCode).json({
    error: { code, message },
  });
}
