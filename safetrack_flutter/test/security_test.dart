import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:safetrack/core/format.dart';
import 'package:safetrack/security/evidence_crypto.dart';
import 'package:safetrack/security/password_hasher.dart';
import 'package:safetrack/security/totp.dart';
import 'package:safetrack/services/motion_monitor.dart';

void main() {
  group('Mots de passe (PBKDF2)', () {
    test('même mot de passe + même sel = même empreinte, vérification OK', () async {
      final salt = PasswordHasher.newSalt();
      final h = await PasswordHasher.hash('Azerty123!', salt);
      expect(h, hasLength(64));
      expect(await PasswordHasher.verify('Azerty123!', salt, h), isTrue);
      expect(await PasswordHasher.verify('azerty123!', salt, h), isFalse);
    });

    test('sel différent = empreinte différente', () {
      final a = PasswordHasher.hashSync('secret', PasswordHasher.newSalt(), rounds: 1000);
      final b = PasswordHasher.hashSync('secret', PasswordHasher.newSalt(), rounds: 1000);
      expect(a, isNot(b));
    });

    test('vecteur de référence PBKDF2-HMAC-SHA256 (RFC 7914)', () {
      // passwd / salt, 1 itération, 64 octets tronqués à 32
      final h = PasswordHasher.hashSync('passwd', toHex('salt'.codeUnits), rounds: 1);
      expect(h, '55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc');
    });

    test('code de récupération lisible et normalisé', () {
      final code = PasswordHasher.newRecoveryCode();
      expect(RegExp(r'^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$').hasMatch(code), isTrue);
      expect(PasswordHasher.normalizeRecoveryCode('ab12-cd34 ef56'), 'AB12CD34EF56');
    });
  });

  group('TOTP (RFC 6238)', () {
    // Secret de test de la RFC : « 12345678901234567890 »
    final secret = Totp.base32Encode('12345678901234567890'.codeUnits);

    test('vecteurs officiels (6 chiffres)', () {
      expect(Totp.codeAt(secret, DateTime.fromMillisecondsSinceEpoch(59 * 1000)), '287082');
      expect(Totp.codeAt(secret, DateTime.fromMillisecondsSinceEpoch(1111111109 * 1000)), '081804');
      expect(Totp.codeAt(secret, DateTime.fromMillisecondsSinceEpoch(1234567890 * 1000)), '005924');
    });

    test('tolère ±30 s de décalage, refuse au-delà', () {
      final now = DateTime.fromMillisecondsSinceEpoch(1234567890 * 1000);
      final code = Totp.codeAt(secret, now);
      expect(Totp.verify(secret, code, now: now.add(const Duration(seconds: 30))), isTrue);
      expect(Totp.verify(secret, code, now: now.add(const Duration(seconds: 95))), isFalse);
      expect(Totp.verify(secret, '12345', now: now), isFalse);
    });

    test('base32 aller-retour', () {
      final bytes = PasswordHasher.randomBytes(20);
      expect(Totp.base32Decode(Totp.base32Encode(bytes)), bytes);
    });
  });

  group('Chiffrement des preuves (AES-256-GCM)', () {
    test('chiffre, supprime l\'original, déchiffre à l\'identique et vérifie le SHA-256', () async {
      final dir = await Directory.systemTemp.createTemp('safetrack_test');
      final plain = File('${dir.path}/audio.m4a')..writeAsBytesSync(List.generate(5000, (i) => i % 251));
      final original = plain.readAsBytesSync();
      final crypto = EvidenceCrypto(PasswordHasher.randomBytes(32));

      final r = await crypto.encryptAndReplace(plain);
      expect(plain.existsSync(), isFalse);
      expect(r.encryptedFile.readAsBytesSync(), isNot(original));
      expect(r.sha256, EvidenceCrypto.sha256Hex(original));

      final out = File('${dir.path}/lecture.m4a');
      expect(await crypto.decryptTo(r.encryptedFile, r.ivBase16, r.sha256, out), isTrue);
      expect(out.readAsBytesSync(), original);
      await dir.delete(recursive: true);
    });

    test('un fichier modifié est détecté', () async {
      final dir = await Directory.systemTemp.createTemp('safetrack_test');
      final plain = File('${dir.path}/a.m4a')..writeAsBytesSync(List.filled(1000, 7));
      final crypto = EvidenceCrypto(PasswordHasher.randomBytes(32));
      final r = await crypto.encryptAndReplace(plain);
      final bytes = r.encryptedFile.readAsBytesSync();
      bytes[10] ^= 0xff;
      r.encryptedFile.writeAsBytesSync(bytes);
      await expectLater(crypto.decrypt(r.encryptedFile, r.ivBase16), throwsA(anything));
      await dir.delete(recursive: true);
    });
  });

  group('Détection de mouvements', () {
    test('3 secousses fortes déclenchent, pas 2', () {
      final d = ShakeDetector();
      const t0 = 1700000000000; // horodatage réel (ms)
      expect(d.process(30, 0, 0, t0), isFalse);
      expect(d.process(30, 0, 0, t0 + 600), isFalse);
      expect(d.process(30, 0, 0, t0 + 1200), isTrue);
      expect(d.process(30, 0, 0, t0 + 5000), isFalse);
    });

    test('chute libre + impact + immobilité = chute confirmée', () {
      final f = FallDetector();
      f.process(0.5, 0, 0, 0);
      f.process(30, 0, 0, 200);
      var t = 200;
      FallState s = FallState.impact;
      while (t < 2400) {
        t += 50;
        s = f.process(0, 0, 9.8, t);
      }
      expect(s, FallState.confirmed);
    });

    test('mouvement normal ne déclenche pas de chute', () {
      final f = FallDetector();
      for (var t = 0; t < 5000; t += 20) {
        expect(f.process(0, 3, 9.8, t), FallState.monitoring);
      }
    });
  });

  group('Utilitaires', () {
    test('distance Haversine Lomé (≈ 1,1 km pour 0,01° de latitude)', () {
      final d = distanceMeters(6.13, 1.22, 6.14, 1.22);
      expect(d, closeTo(1112, 5));
    });

    test('numéro nettoyé', () {
      expect(cleanPhone(' +228 90-00 00.00 '), '+22890000000');
    });
  });
}
