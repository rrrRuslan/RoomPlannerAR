import 'dart:io';
import 'dart:typed_data';

import 'package:riverpod_annotation/riverpod_annotation.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';

part 'model_file_verifier.g.dart';

/// Whether a downloaded file opens as a 3D model.
abstract interface class ModelFileVerifier {
  Future<bool> isModel(File file, ModelFormat format);
}

/// TEMPORARY, to be replaced by the check of `packages/ar_bridge` (KAN-72,
/// task 6.1): looks at the container header only and does not prove that the
/// model can be rendered.
class HeaderModelFileVerifier implements ModelFileVerifier {
  const HeaderModelFileVerifier();

  @override
  Future<bool> isModel(File file, ModelFormat format) async {
    final handle = await file.open();
    try {
      final head = await handle.read(30);
      if (head.length < 12) return false;
      final data = ByteData.sublistView(head);
      switch (format) {
        case ModelFormat.glb:
          // magic "glTF", version 2, total length.
          return data.getUint32(0, Endian.little) == 0x46546C67 &&
              data.getUint32(4, Endian.little) == 2 &&
              data.getUint32(8, Endian.little) == await handle.length();
        case ModelFormat.usdz:
          // ZIP local file header whose first entry is a `.usdc` layer.
          if (head.length < 30 ||
              data.getUint32(0, Endian.little) != 0x04034B50) {
            return false;
          }
          final name = await handle.read(data.getUint16(26, Endian.little));
          return String.fromCharCodes(name).toLowerCase().endsWith('.usdc');
      }
    } finally {
      await handle.close();
    }
  }
}

@riverpod
ModelFileVerifier modelFileVerifier(Ref ref) => const HeaderModelFileVerifier();
