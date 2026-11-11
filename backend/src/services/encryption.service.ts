import crypto from 'node:crypto';
import { config } from '../config/index.js';

const ALGORITHM = 'aes-256-gcm';
const KEY_LENGTH = 32;
const IV_LENGTH = 16;
const AUTH_TAG_LENGTH = 16;

export interface EncryptionResult {
  encryptedData: Buffer;
  wrappedKey: string;   // hex
  iv: string;           // hex
}

export interface DecryptionInput {
  encryptedData: Buffer;
  wrappedKey: string;
  iv: string;
}

function getMasterKey(): Buffer {
  return Buffer.from(config.encryptionMasterKey, 'hex');
}

/**
 * Generate a random data key
 */
function generateDataKey(): Buffer {
  return crypto.randomBytes(KEY_LENGTH);
}

/**
 * Wrap (encrypt) a data key with the master key
 */
function wrapKey(dataKey: Buffer): { wrappedKey: string; iv: string } {
  const masterKey = getMasterKey();
  const iv = crypto.randomBytes(IV_LENGTH);
  const cipher = crypto.createCipheriv(ALGORITHM, masterKey, iv);
  const encrypted = Buffer.concat([cipher.update(dataKey), cipher.final()]);
  const authTag = cipher.getAuthTag();
  const wrapped = Buffer.concat([encrypted, authTag]);
  return {
    wrappedKey: wrapped.toString('hex'),
    iv: iv.toString('hex'),
  };
}

/**
 * Unwrap (decrypt) a data key using the master key
 */
function unwrapKey(wrappedKeyHex: string, ivHex: string): Buffer {
  const masterKey = getMasterKey();
  const wrapped = Buffer.from(wrappedKeyHex, 'hex');
  const iv = Buffer.from(ivHex, 'hex');

  const authTag = wrapped.subarray(wrapped.length - AUTH_TAG_LENGTH);
  const encrypted = wrapped.subarray(0, wrapped.length - AUTH_TAG_LENGTH);

  const decipher = crypto.createDecipheriv(ALGORITHM, masterKey, iv);
  decipher.setAuthTag(authTag);
  return Buffer.concat([decipher.update(encrypted), decipher.final()]);
}

/**
 * Encrypt data with a new random data key, then wrap the data key with master key
 */
export function encryptData(plaintext: Buffer): EncryptionResult {
  const dataKey = generateDataKey();
  const dataIv = crypto.randomBytes(IV_LENGTH);

  const cipher = crypto.createCipheriv(ALGORITHM, dataKey, dataIv);
  const encrypted = Buffer.concat([cipher.update(plaintext), cipher.final()]);
  const authTag = cipher.getAuthTag();

  // Combine: dataIv + authTag + encrypted
  const encryptedData = Buffer.concat([dataIv, authTag, encrypted]);

  // Wrap data key
  const { wrappedKey, iv } = wrapKey(dataKey);

  return { encryptedData, wrappedKey, iv };
}

/**
 * Decrypt data: unwrap data key, then decrypt the data
 */
export function decryptData(input: DecryptionInput): Buffer {
  const dataKey = unwrapKey(input.wrappedKey, input.iv);

  const dataIv = input.encryptedData.subarray(0, IV_LENGTH);
  const authTag = input.encryptedData.subarray(IV_LENGTH, IV_LENGTH + AUTH_TAG_LENGTH);
  const encrypted = input.encryptedData.subarray(IV_LENGTH + AUTH_TAG_LENGTH);

  const decipher = crypto.createDecipheriv(ALGORITHM, dataKey, dataIv);
  decipher.setAuthTag(authTag);

  return Buffer.concat([decipher.update(encrypted), decipher.final()]);
}
