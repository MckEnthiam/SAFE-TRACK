import { describe, it, expect } from 'vitest';
import crypto from 'node:crypto';
import { encryptData, decryptData } from '../src/services/encryption.service.js';
import { hashSha256Buffer } from '../src/utils/crypto.js';

describe('Encryption Service', () => {
  it('should encrypt and decrypt data accurately with AES-256-GCM envelope encryption', () => {
    const originalText = 'Sensible SafeTrack Audio Recording Evidence - 12345';
    const originalBuffer = Buffer.from(originalText, 'utf-8');
    const originalHash = hashSha256Buffer(originalBuffer);

    // 1. Encrypt data
    const encryptionResult = encryptData(originalBuffer);
    expect(encryptionResult).toBeDefined();
    expect(encryptionResult.encryptedData).toBeInstanceOf(Buffer);
    expect(encryptionResult.wrappedKey).toBeTypeOf('string');
    expect(encryptionResult.iv).toBeTypeOf('string');

    // Ensure cipher text is not identical to plaintext
    expect(encryptionResult.encryptedData.equals(originalBuffer)).toBe(false);

    // 2. Decrypt data
    const decryptedBuffer = decryptData({
      encryptedData: encryptionResult.encryptedData,
      wrappedKey: encryptionResult.wrappedKey,
      iv: encryptionResult.iv,
    });

    // 3. Verify integrity
    const decryptedHash = hashSha256Buffer(decryptedBuffer);
    expect(decryptedHash).toBe(originalHash);
    expect(decryptedBuffer.toString('utf-8')).toBe(originalText);
  });

  it('should handle large binary buffers and verify integrity', () => {
    const randomBinary = crypto.randomBytes(1024 * 64); // 64 KB
    const expectedHash = hashSha256Buffer(randomBinary);

    const { encryptedData, wrappedKey, iv } = encryptData(randomBinary);
    const decrypted = decryptData({ encryptedData, wrappedKey, iv });

    expect(hashSha256Buffer(decrypted)).toBe(expectedHash);
    expect(decrypted.equals(randomBinary)).toBe(true);
  });

  it('should fail decryption if ciphertext or auth tag is corrupted', () => {
    const buffer = Buffer.from('Confidential data', 'utf-8');
    const { encryptedData, wrappedKey, iv } = encryptData(buffer);

    // Corrupt one byte in the ciphertext
    const corrupted = Buffer.from(encryptedData);
    corrupted[corrupted.length - 1] ^= 0xff;

    expect(() => {
      decryptData({ encryptedData: corrupted, wrappedKey, iv });
    }).toThrow();
  });
});
