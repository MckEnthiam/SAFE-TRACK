import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:pointycastle/export.dart';

import 'password_hasher.dart';

/// Résultat du chiffrement d'un enregistrement.
class EncryptionResult {
  final File encryptedFile;
  final String sha256;
  final String ivBase16;
  final int originalSize;
  EncryptionResult(this.encryptedFile, this.sha256, this.ivBase16, this.originalSize);
}

/// Chiffrement des preuves audio en AES-256-GCM. La clé (256 bits aléatoires) est conservée
/// dans le coffre sécurisé du téléphone (Android Keystore / Trousseau iOS) et ne quitte jamais l'appareil.
class EvidenceCrypto {
  EvidenceCrypto(this._key);

  static const algorithm = 'AES-256-GCM';
  static const keyLength = 256;

  final Uint8List _key;

  static String sha256Hex(List<int> bytes) => sha256.convert(bytes).toString();

  static Uint8List _run(bool encrypt, Uint8List key, Uint8List iv, Uint8List data) {
    final cipher = GCMBlockCipher(AESEngine())..init(encrypt, AEADParameters(KeyParameter(key), 128, iv, Uint8List(0)));
    return cipher.process(data);
  }

  /// Chiffre le fichier, supprime l'original et retourne l'empreinte SHA-256 du contenu clair.
  Future<EncryptionResult> encryptAndReplace(File plain) async {
    final key = _key;
    final path = plain.path;
    final result = await Isolate.run(() {
      final bytes = File(path).readAsBytesSync();
      final iv = PasswordHasher.randomBytes(12);
      final encrypted = _run(true, key, iv, bytes);
      final out = File('$path.enc')..writeAsBytesSync(encrypted, flush: true);
      return [out.path, sha256Hex(bytes), toHex(iv), bytes.length];
    });
    try {
      await plain.delete();
    } catch (_) {}
    return EncryptionResult(File(result[0] as String), result[1] as String, result[2] as String, result[3] as int);
  }

  Future<Uint8List> decrypt(File encrypted, String ivHex) {
    final key = _key;
    final path = encrypted.path;
    return Isolate.run(() => _run(false, key, fromHex(ivHex), File(path).readAsBytesSync()));
  }

  /// Déchiffre vers [out] et indique si l'empreinte SHA-256 correspond (intégrité).
  Future<bool> decryptTo(File encrypted, String ivHex, String expectedSha, File out) async {
    final bytes = await decrypt(encrypted, ivHex);
    await out.parent.create(recursive: true);
    await out.writeAsBytes(bytes, flush: true);
    return sha256Hex(bytes).toLowerCase() == expectedSha.toLowerCase();
  }
}
