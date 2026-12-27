import 'dart:typed_data';

/// Incremental SHA-256 (FIPS 180-4), for checking a file while it streams in:
/// the project has no direct dependency that provides it.
class Sha256 {
  final _state = Uint32List.fromList(const [
    0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, //
    0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
  ]);
  final _block = Uint8List(64);
  final _w = Uint32List(64);
  int _filled = 0;
  int _length = 0;

  void add(List<int> bytes) {
    _length += bytes.length;
    var offset = 0;
    while (offset < bytes.length) {
      final rest = bytes.length - offset;
      final n = rest < 64 - _filled ? rest : 64 - _filled;
      _block.setRange(_filled, _filled + n, bytes, offset);
      _filled += n;
      offset += n;
      if (_filled == 64) _compress();
    }
  }

  /// Lower-case hex digest. The object cannot be used afterwards.
  String close() {
    final bits = _length * 8;
    final padding = Uint8List(((_length + 8) ~/ 64 + 1) * 64 - _length);
    padding[0] = 0x80;
    ByteData.sublistView(padding).setUint64(padding.length - 8, bits);
    add(padding);
    return [for (final v in _state) v.toRadixString(16).padLeft(8, '0')].join();
  }

  static int _rotr(int x, int n) => ((x >> n) | (x << (32 - n))) & 0xffffffff;

  void _compress() {
    _filled = 0;
    final data = ByteData.sublistView(_block);
    final w = _w;
    for (var i = 0; i < 16; i++) {
      w[i] = data.getUint32(i * 4);
    }
    for (var i = 16; i < 64; i++) {
      final x = w[i - 15], y = w[i - 2];
      final s0 = _rotr(x, 7) ^ _rotr(x, 18) ^ (x >> 3);
      final s1 = _rotr(y, 17) ^ _rotr(y, 19) ^ (y >> 10);
      w[i] = w[i - 16] + s0 + w[i - 7] + s1; // Uint32List wraps around
    }
    var a = _state[0], b = _state[1], c = _state[2], d = _state[3];
    var e = _state[4], f = _state[5], g = _state[6], h = _state[7];
    for (var i = 0; i < 64; i++) {
      final s1 = _rotr(e, 6) ^ _rotr(e, 11) ^ _rotr(e, 25);
      final ch = (e & f) ^ (~e & g);
      final t1 = (h + s1 + ch + _k[i] + w[i]) & 0xffffffff;
      final s0 = _rotr(a, 2) ^ _rotr(a, 13) ^ _rotr(a, 22);
      final maj = (a & b) ^ (a & c) ^ (b & c);
      h = g;
      g = f;
      f = e;
      e = (d + t1) & 0xffffffff;
      d = c;
      c = b;
      b = a;
      a = (t1 + s0 + maj) & 0xffffffff;
    }
    final next = [a, b, c, d, e, f, g, h];
    for (var i = 0; i < 8; i++) {
      _state[i] += next[i];
    }
  }

  // dart format off
  static const _k = <int>[
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1,
    0x923f82a4, 0xab1c5ed5, 0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3,
    0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174, 0xe49b69c1, 0xefbe4786,
    0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147,
    0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
    0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85, 0xa2bfe8a1, 0xa81a664b,
    0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a,
    0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208,
    0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
  ];
  // dart format on
}
