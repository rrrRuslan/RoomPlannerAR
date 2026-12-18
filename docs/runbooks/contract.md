# Runbook: перевірки контракту (`contract.yml`)

Контракт — `contracts/openapi.yaml` (OpenAPI 3.1), правила — `contracts/.spectral.yaml`. Процес зміни описано в docs/PROJECT.md, розд. 8. Workflow `.github/workflows/contract.yml` запускається на PR і push у `main`, якщо змінилися `contracts/**` або сам workflow.

## Що робить CI

| Job | Що перевіряє |
| --- | --- |
| `spectral` | Spectral 6.17.1, `--fail-severity warn`: попередження теж валять перевірку |
| `oasdiff` | лише на PR: `oasdiff breaking` проти `main` (v1.46.0, checksum у workflow), падає на рівні ERR |
| `generate` | openapi-generator 7.14.0 (docker-образ за digest): `kotlin-spring`, `kotlin` (jvm-retrofit2), `dart-dio` у каталог раннера |
| `build-backend` | `cd backend && ./gradlew compileKotlin` |
| `build-android` | `cd android && ./gradlew :core:network:compileDebugKotlin` (SDK `platforms;android-37.0`) |
| `docs-html` | HTML-документація Redocly 2.97.0 як artifact `api-docs-html` (7 днів), у `docs/api/` не комітиться |

Flutter-збірки в цьому workflow немає: `flutter_app/packages/api_client` ще не існує. Коли пакет з'явиться, додати job.

## Локальний запуск

Spectral (потрібен Node 22):

```bash
npm install -g @stoplight/spectral-cli@6.17.1
spectral lint --ruleset contracts/.spectral.yaml --fail-severity warn contracts/openapi.yaml
```

oasdiff (macOS: `brew install oasdiff`; або реліз з https://github.com/oasdiff/oasdiff/releases, звірити sha256 із `checksums.txt`):

```bash
mkdir -p /tmp/base && git archive origin/main contracts | tar -x -C /tmp/base
oasdiff breaking /tmp/base/contracts/openapi.yaml contracts/openapi.yaml --fail-on ERR
# усі зміни, а не лише ламаючі:
oasdiff changelog /tmp/base/contracts/openapi.yaml contracts/openapi.yaml
```

Prism mock-сервер (клієнти без бекенду; порт 4010):

```bash
npx @stoplight/prism-cli mock contracts/openapi.yaml
# приклад: curl -i http://127.0.0.1:4010/api/v1/<шлях з контракту>
```

Генерація клієнтів локально без CI: збірки бекенду й Android самі запускають генератор (`./gradlew compileKotlin`, `./gradlew :core:network:compileDebugKotlin`). Dart-клієнт:

```bash
docker run --rm -v "$PWD/contracts:/contracts:ro" -v "$PWD/build-gen:/out" \
  openapitools/openapi-generator-cli:v7.14.0 generate -i /contracts/openapi.yaml -g dart-dio -o /out/dart-dio
```

## Оновлення закріплених версій

Версії лежать у блоці `env` workflow. Spectral, Redocly, oasdiff і генератор змінюємо окремим PR.

- oasdiff: нова версія + новий sha256 з `checksums.txt` того ж релізу (рядок `oasdiff_<версія>_linux_amd64.tar.gz`).
- openapi-generator: тримати в одній версії з `backend/gradle/libs.versions.toml` і `android/gradle/libs.versions.toml`; новий digest: `docker buildx imagetools inspect openapitools/openapi-generator-cli:v<версія>`.

## Типові збої

- Spectral падає: виправити контракт (правила в `contracts/.spectral.yaml`); контракт змінює лише `architect`.
- oasdiff знайшов ламаючу зміну: або повернути сумісність, або нова версія API (`/api/v2`) за рішенням техліда.
- `build-android`: `Failed to find target android-37.0`: перевірити крок sdkmanager і чи доступна платформа на раннері.
- `generate` / збірка падає, а Spectral зелений: контракт валідний, але генератор не підтримує конструкцію; описати в тікеті `architect`.

## Що має зробити техлід

- Додати `spectral` і `oasdiff` у required checks (Settings, Branches, `main`) після першого зеленого запуску. Імена jobs: `Spectral lint`, `oasdiff breaking changes`.
- `oasdiff` на PR, що створює файл уперше, пропускається (немає бази).
