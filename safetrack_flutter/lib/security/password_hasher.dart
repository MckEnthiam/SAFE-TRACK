import 'dart:convert';
import 'dart:isolate';
import 'dart:math';
import 'dart:typed_data';

import 'package:pointycastle/export.dart';

/// Hachage des mots de passe avec PBKDF2-HMAC-SHA256 (sel aléatoire de 16 octets).
/// Le mot de passe n'est jamais stocké en clair. Compatible avec la version Android native.
class PasswordHasher {
  PasswordHasher._();

  static const iterations = 120000;
  static const _keyLength = 32;
  static final _rnd = Random.secure();

  static String newSalt() => toHex(randomBytes(16));

  static Uint8List randomBytes(int n) => Uint8List.fromList(List.generate(n, (_) => _rnd.nextInt(256)));

  /// Calcul synchrone (à utiliser hors du fil d'interface).
  static String hashSync(String password, String saltHex, {int rounds = iterations}) {
    final derivator = PBKDF2KeyDerivator(HMac(SHA256Digest(), 64))
      ..init(Pbkdf2Parameters(fromHex(saltHex), rounds, _keyLength));
    return toHex(derivator.process(Uint8List.fromList(utf8.encode(password))));
  }

  /// Calcul dans un isolate séparé : l'interface reste fluide (≈ 120 000 itérations).
  static Future<String> hash(String password, String saltHex) =>
      Isolate.run(() => hashSync(password, saltHex));

  static Future<bool> verify(String password, String saltHex, String expectedHex) async {
    final computed = fromHex(await hash(password, saltHex));
    return constantTimeEquals(computed, fromHex(expectedHex));
  }

  static bool constantTimeEquals(List<int> a, List<int> b) {
    if (a.length != b.length) return false;
    var diff = 0;
    for (var i = 0; i < a.length; i++) {
      diff |= a[i] ^ b[i];
    }
    return diff == 0;
  }

  /// Code de récupération lisible, ex : 7KQ2-M9XD-4TPA
  static String newRecoveryCode() {
    const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    return List.generate(3, (_) => List.generate(4, (_) => alphabet[_rnd.nextInt(alphabet.length)]).join())
        .join('-');
  }

  static String normalizeRecoveryCode(String code) =>
      code.toUpperCase().replaceAll(RegExp(r'[^A-Z0-9]'), '');
}

String toHex(List<int> bytes) => bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join();

Uint8List fromHex(String hex) {
  final clean = hex.length.isEven ? hex : '0$hex';
  final out = Uint8List(clean.length ~/ 2);
  for (var i = 0; i < out.length; i++) {
    out[i] = int.parse(clean.substring(i * 2, i * 2 + 2), radix: 16);
  }
  return out;
}
