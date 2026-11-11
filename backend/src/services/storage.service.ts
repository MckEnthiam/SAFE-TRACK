import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

export interface StorageProvider {
  save(filePath: string, data: Buffer): Promise<void>;
  read(filePath: string): Promise<Buffer>;
  delete(filePath: string): Promise<void>;
  exists(filePath: string): Promise<boolean>;
}

class LocalStorageProvider implements StorageProvider {
  private baseDir: string;

  constructor(baseDir?: string) {
    this.baseDir = baseDir || path.resolve(__dirname, '../../storage');
  }

  private resolve(filePath: string): string {
    return path.join(this.baseDir, filePath);
  }

  async save(filePath: string, data: Buffer): Promise<void> {
    const fullPath = this.resolve(filePath);
    const dir = path.dirname(fullPath);
    if (!fs.existsSync(dir)) {
      fs.mkdirSync(dir, { recursive: true });
    }
    fs.writeFileSync(fullPath, data);
  }

  async read(filePath: string): Promise<Buffer> {
    return fs.readFileSync(this.resolve(filePath));
  }

  async delete(filePath: string): Promise<void> {
    const fullPath = this.resolve(filePath);
    if (fs.existsSync(fullPath)) {
      fs.unlinkSync(fullPath);
    }
  }

  async exists(filePath: string): Promise<boolean> {
    return fs.existsSync(this.resolve(filePath));
  }
}

let provider: StorageProvider = new LocalStorageProvider();

export function getStorageProvider(): StorageProvider {
  return provider;
}

export function setStorageProvider(p: StorageProvider): void {
  provider = p;
}
