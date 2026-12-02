import 'dart:typed_data';

import 'package:crypto/crypto.dart';

import 'password_hasher.dart';

/// Authentification à deux facteurs hors-ligne (TOTP, RFC 6238).
/// Compatible Google Authenticator, Microsoft Authenticator, Aegis…
class Totp {
  Totp._();

  static const _base32 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  static const period = 30;
  static const digits = 6;

  static String newSecret() => base32Encode(PasswordHasher.randomBytes(20));

  static String otpAuthUri(String secret, String account) =>
      'otpauth://totp/SafeTrack:${Uri.encodeComponent(account)}?secret=$secret&issuer=SafeTrack&digits=$digits&period=$period';

  static String codeAt(String secret, DateTime time) =>
      generate(base32Decode(secret), time.millisecondsSinceEpoch ~/ 1000 ~/ period);

  /// Vérifie le code en tolérant un décalage d'horloge de ±1 période (30 s).
  static bool verify(String secret, String code, {DateTime? now}) {
    final clean = code.replaceAll(RegExp(r'\D'), '');
    if (clean.length != digits) return false;
    final key = base32Decode(secret);
    final counter = (now ?? DateTime.now()).millisecondsSinceEpoch ~/ 1000 ~/ period;
    for (var d = -1; d <= 1; d++) {
      if (generate(key, counter + d) == clean) return true;
    }
    return false;
  }

  static String generate(List<int> key, int counter) {
    final msg = ByteData(8)..setInt64(0, counter);
    final hash = Hmac(sha1, key).convert(msg.buffer.asUint8List()).bytes;
    final offset = hash[hash.length - 1] & 0x0f;
    final binary = ((hash[offset] & 0x7f) << 24) |
        ((hash[offset + 1] & 0xff) << 16) |
        ((hash[offset + 2] & 0xff) << 8) |
        (hash[offset + 3] & 0xff);
    return (binary % 1000000).toString().padLeft(digits, '0');
  }

  static String base32Encode(List<int> data) {
    final sb = StringBuffer();
    var buffer = 0, bits = 0;
    for (final b in data) {
      buffer = ((buffer << 8) | (b & 0xff)) & 0xffff;
      bits += 8;
      while (bits >= 5) {
        sb.write(_base32[(buffer >> (bits - 5)) & 0x1f]);
        bits -= 5;
      }
    }
    if (bits > 0) sb.write(_base32[(buffer << (5 - bits)) & 0x1f]);
    return sb.toString();
  }

  static Uint8List base32Decode(String input) {
    final out = <int>[];
    var buffer = 0, bits = 0;
    for (final c in input.toUpperCase().split('')) {
      final v = _base32.indexOf(c);
      if (v < 0) continue;
      buffer = ((buffer << 5) | v) & 0xffff;
      bits += 5;
      if (bits >= 8) {
        out.add((buffer >> (bits - 8)) & 0xff);
        bits -= 8;
      }
    }
    return Uint8List.fromList(out);
  }
}
