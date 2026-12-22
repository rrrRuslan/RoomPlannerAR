#!/usr/bin/env bash
# Generates packages/api_client from contracts/openapi.yaml (dart-dio).
# Needs `openapi-generator` 7.27.0 (brew install openapi-generator, or the
# openapi-generator-cli npm package pinned to 7.27.0). The output is ignored by
# git. NOT used by the app yet and not run in CI: the launch data goes through
# Dio directly (raw body, ETag, streaming size limit; see CLAUDE.md). It is kept
# for the next slice that needs the generated DTOs; whoever needs them adds
# `api_client: {path: packages/api_client}` to pubspec.yaml and the CI step.
# Existing output is overwritten;
# delete the package directory by hand first if the contract removed schemas.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
out="$root/flutter_app/packages/api_client"
# Relative paths: the generator cannot resolve $ref in a path with a space.
(cd "$root" && openapi-generator generate -g dart-dio -i contracts/openapi.yaml \
  -o flutter_app/packages/api_client \
  --additional-properties=pubName=api_client,serializationLibrary=json_serializable)
# The generator emits sdk ">=3.5.0", but json_serializable output uses
# null-aware elements (Dart 3.8): raise the language version.
sed -i.bak "s/'>=3.5.0 <4.0.0'/'>=3.8.0 <4.0.0'/" "$out/pubspec.yaml"
rm "$out/pubspec.yaml.bak"
cd "$out"
flutter pub get
dart run build_runner build -d
dart format . >/dev/null  # keeps the repo-wide format check green
