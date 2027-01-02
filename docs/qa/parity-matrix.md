# Матриця паритету

Оновлює `qa` після кожного прогону E2E; першу версію створює `spec-analyst` у фазі 1. Правила — [docs/PROJECT.md](../PROJECT.md), розділ 13.

Позначки: ✅ проходить · 🟡 частково · ❌ не реалізовано · — не стосується.

Пріоритет: `must` — обовʼязково для першого релізу (рішення техліда 2026-12-18: усі рядки `must`).

Зріз: номер вертикального зрізу фази 3, у якому рядок має стати зеленим (`1`–`15`, зріз 7 поділено на `7a` і `7b`). Порядок зрізів, правило призначення рядків і правило закриття — [ADR-011](../adr/ADR-011-phase-3-slices.md). Зріз закрито, коли всі його рядки ✅ у всіх колонках, крім «—». Коли рядок отримує ✅ (ручна перевірка чи автотест) — там само, п. 3. Зріз «—» — рядок відкладено: він не належить до жодного зрізу й не блокує їх закриття (`item-stacking`, рішення техліда 2027-01-02).

| Функція | Spec | Тікет | Пріоритет | Зріз | Бекенд | Android | Flutter iOS | Flutter Android |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Branded splash on cold start | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Launch data is loaded once per cold start | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Launch loading state | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Android back on launch screens | app-launch | KAN-19 | must | 1 | — | ❌ | — | ❌ |
| Launch data cache | app-launch | KAN-19 | must | 1 | ❌ | ❌ | ❌ | ❌ |
| Launch data parts are validated independently | app-launch | KAN-19 | must | 1 | ❌ | ❌ | ❌ | ❌ |
| Launch error state without cached catalog | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Launch offline state without cached catalog | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Forced update blocks the app | app-launch | KAN-19 | must | 1 | ❌ | ❌ | ❌ | ❌ |
| Update action opens the store page | app-launch | KAN-19 | must | 1 | ❌ | ❌ | ❌ | ❌ |
| Soft update can be postponed | app-launch | KAN-19 | must | 1 | ❌ | ❌ | ❌ | ❌ |
| Version comparison | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Launch routing | app-launch | KAN-19 | must | 5 | — | ❌ | ❌ | ❌ |
| Onboarding is shown until completed | app-launch | KAN-19 | must | 5 | — | ❌ | ❌ | ❌ |
| Launch screens support large text | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Cached launch data is refreshed in session | app-launch | KAN-19 | must | 1 | — | ❌ | ❌ | ❌ |
| Connection state is tracked across the app | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Connection lost banner | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Connection banners wait for the launch splash | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Connection restored banner | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Connection banners are accessible | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Failed loads show offline or error state | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| Previously loaded data stays available offline | connectivity | KAN-20 | must | 2 | — | ✅ | 🟡 | ✅ |
| Failed loads are retried after the connection is restored | connectivity | KAN-20 | must | 1 | — | ❌ | ❌ | ❌ |
| User network actions give feedback while offline | connectivity | KAN-20 | must | 2 | — | ✅ | 🟡 | ✅ |
| Interrupted downloads end in a retryable state | connectivity | KAN-20 | must | 2 | — | ✅ | ✅ | ✅ |
| On-device features work without connection | connectivity | KAN-20 | must | 11 | — | ❌ | ❌ | ❌ |
| Permissions are requested only at the moment of need | permissions | KAN-21 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| The app requests only camera and gallery access | permissions | KAN-21 | must | 15 | — | ❌ | ❌ | ❌ |
| Explanation precedes the first system request | permissions | KAN-21 | must | 6 | — | 🟡 | ✅ | ✅ |
| Repeated request after a denial follows platform rules | permissions | KAN-21 | must | 6 | — | 🟡 | ✅ | 🟡 |
| Denied permission offers a way to Settings | permissions | KAN-21 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Permission blocked by policy is reported without Settings | permissions | KAN-21 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| AR and room scanning require only the camera | permissions | KAN-21 | must | 8 | — | ❌ | ❌ | ❌ |
| Saving media to the gallery | permissions | KAN-21 | must | 10 | — | ❌ | ❌ | ❌ |
| Video recording requires no microphone or screen recording consent | permissions | KAN-21 | must | 10 | — | ❌ | ❌ | ❌ |
| Permission status is checked before every action | permissions | KAN-21 | must | 6 | — | ✅ | ✅ | ✅ |
| Denied permission does not block unrelated features | permissions | KAN-21 | must | 10 | — | ❌ | ❌ | ❌ |
| Minimum OS versions | device-support | KAN-22 | must | 1 | — | ❌ | ❌ | ❌ |
| Phones only | device-support | KAN-22 | must | 15 | — | ❌ | ❌ | ❌ |
| Portrait orientation only | device-support | KAN-22 | must | 1 | — | ❌ | ❌ | ❌ |
| On-device AR support detection | device-support | KAN-22 | must | 1 | — | ❌ | ❌ | ❌ |
| ARCore services install and update on Android | device-support | KAN-22 | must | 6 | — | 🟡 | — | 🟡 |
| AR requirement declared in stores | device-support | KAN-22 | must | 15 | — | ❌ | ❌ | ❌ |
| Unsupported device state | device-support | KAN-22 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Designs mode on every supported device | device-support | KAN-22 | must | 6 | — | ✅ | 🟡 | ✅ |
| Scans mode availability | device-support | KAN-22 | must | 3 | — | 🟡 | 🟡 | 🟡 |
| Scan method by device capability | device-support | KAN-22 | must | 8 | — | ❌ | ❌ | ❌ |
| Depth-dependent occlusion | device-support | KAN-22 | must | 7b | — | ❌ | ❌ | ❌ |
| Lower-accuracy warning eligibility | device-support | KAN-22 | must | 8 | — | ❌ | ❌ | ❌ |
| Consistent capability rules across clients | device-support | KAN-22 | must | 8 | — | ❌ | ❌ | ❌ |
| Consent before data collection | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Consent can be changed later | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| No personal data in analytics and crash reports | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| No advertising identifier and no tracking | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Event naming | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Common user properties | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Error codes from a fixed list | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Event delivery without network | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Non-production builds are isolated | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Screen view events | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Dialog events | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Onboarding and user guide events | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Gallery events | analytics | KAN-23 | must | 11 | — | ❌ | ❌ | ❌ |
| Room scan events | analytics | KAN-23 | must | 8 | — | ❌ | ❌ | ❌ |
| Floor plan export events | analytics | KAN-23 | must | 12 | — | ❌ | ❌ | ❌ |
| AR session and design events | analytics | KAN-23 | must | 13 | — | ❌ | ❌ | ❌ |
| Plan alignment events | analytics | KAN-23 | must | 13 | — | ❌ | ❌ | ❌ |
| Design save events | analytics | KAN-23 | must | 11 | — | ❌ | ❌ | ❌ |
| AR tracking hint events | analytics | KAN-23 | must | 6 | — | ❌ | ❌ | ❌ |
| Model catalog events | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Model placement events | analytics | KAN-23 | must | 7b | — | ❌ | ❌ | ❌ |
| Media capture events | analytics | KAN-23 | must | 10 | — | ❌ | ❌ | ❌ |
| Permission events | analytics | KAN-23 | must | 10 | — | ❌ | ❌ | ❌ |
| Connectivity and engagement events | analytics | KAN-23 | must | 14 | — | ❌ | ❌ | ❌ |
| Crash reporting | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Non-fatal error reporting | analytics | KAN-23 | must | 5 | — | ❌ | ❌ | ❌ |
| Externalized interface strings | localization | KAN-24 | must | 1 | — | ❌ | ❌ | ❌ |
| Fallback to English for unsupported languages | localization | KAN-24 | must | 1 | — | ❌ | ❌ | ❌ |
| Plural and parameterized strings | localization | KAN-24 | must | 3 | — | ✅ | ✅ | ✅ |
| Locale-aware number formatting | localization | KAN-24 | must | 9 | — | 🟡 | 🟡 | 🟡 |
| Locale-aware date and time formatting | localization | KAN-24 | must | 3 | — | ✅ | ✅ | ✅ |
| Measurement system follows the device region | localization | KAN-24 | must | 8 | — | ❌ | ❌ | ❌ |
| Measurement display formats | localization | KAN-24 | must | 12 | — | ❌ | ❌ | ❌ |
| Locale-independent saved data | localization | KAN-24 | must | 11 | — | ❌ | ❌ | ❌ |
| Backend content language | localization | KAN-24 | must | 4 | ❌ | ❌ | ❌ | ❌ |
| Platform messages are not shown verbatim | localization | KAN-24 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Exported documents follow locale rules | localization | KAN-24 | must | 12 | — | ❌ | ❌ | ❌ |
| Layouts tolerate longer translations | localization | KAN-24 | must | 1 | — | ❌ | ❌ | ❌ |
| First-launch intro screen | onboarding | KAN-25 | must | 5 | — | ❌ | ❌ | ❌ |
| Intro video during onboarding | onboarding | KAN-25 | must | 5 | ❌ | ❌ | ❌ | ❌ |
| Usage tips confirmation completes onboarding | onboarding | KAN-25 | must | 5 | — | ❌ | ❌ | ❌ |
| Onboarding completion is recorded only on finish | onboarding | KAN-25 | must | 5 | — | ❌ | ❌ | ❌ |
| Lower-accuracy warning before the first AR session | onboarding | KAN-25 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Editor basics tips are shown once | onboarding | KAN-25 | must | 7a | — | ❌ | ❌ | ❌ |
| Model editing tips are shown once | onboarding | KAN-25 | must | 7a | — | ❌ | ❌ | ❌ |
| Editor tips do not block the editor | onboarding | KAN-25 | must | 7a | — | ❌ | ❌ | ❌ |
| One-time screens support large text | onboarding | KAN-25 | must | 5 | — | ❌ | ❌ | ❌ |
| Guide entry on the main screen | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide menu sections | user-guide | KAN-26 | must | 4 | ❌ | ❌ | ❌ | ❌ |
| Scans section follows scans mode availability | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide menu states | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide player navigation | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide video playback | user-guide | KAN-26 | must | 4 | ❌ | ❌ | ❌ | ❌ |
| Guide video advances to the next topic | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide full-screen video | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Guide video load failures | user-guide | KAN-26 | must | 4 | ❌ | ❌ | ❌ | ❌ |
| Guide screens are accessible | user-guide | KAN-26 | must | 4 | — | ❌ | ❌ | ❌ |
| Catalog content comes from launch data | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Catalog items without required data are hidden | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Catalog availability states | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Room selection | model-catalog | KAN-27 | must | 2 | — | ✅ | ✅ | ✅ |
| Unavailable rooms and categories are shown as coming soon | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Category model list | model-catalog | KAN-27 | must | 2 | — | ✅ | ✅ | ✅ |
| Tag filtering | model-catalog | KAN-27 | must | 2 | — | ✅ | ✅ | ✅ |
| Applied tags are shown above the model grid | model-catalog | KAN-27 | must | 2 | — | ✅ | ✅ | ✅ |
| Model is downloaded on first selection | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Model download failures are reported | model-catalog | KAN-27 | must | 2 | — | ✅ | 🟡 | ✅ |
| Downloaded models are cached on the device | model-catalog | KAN-27 | must | 2 | — | ✅ | ✅ | ✅ |
| Model version updates | model-catalog | KAN-27 | must | 2 | ✅ | ✅ | ✅ | ✅ |
| Catalog entry and exit | model-catalog | KAN-27 | must | 7a | — | ❌ | ❌ | ❌ |
| Model replacement selection | model-catalog | KAN-27 | must | 7b | — | ❌ | ❌ | ❌ |
| Catalog screens are accessible | model-catalog | KAN-27 | must | 2 | — | 🟡 | 🟡 | 🟡 |
| Gallery main screen | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Designs and Scans tabs | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Create actions on the main screen | gallery | KAN-28 | must | 6 | — | ✅ | ✅ | ✅ |
| Gallery item card | gallery | KAN-28 | must | 3 | — | ✅ | ✅ | ✅ |
| Grouping by date | gallery | KAN-28 | must | 3 | — | ✅ | ✅ | ✅ |
| Gallery content loading | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Empty tab state | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Search by name | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| List and grid views | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Open a saved design | gallery | KAN-28 | must | 11 | — | ❌ | ❌ | ❌ |
| Open a saved scan | gallery | KAN-28 | must | 9 | — | ❌ | ❌ | ❌ |
| Selection mode | gallery | KAN-28 | must | 3 | — | ✅ | ✅ | ✅ |
| Delete confirmation | gallery | KAN-28 | must | 3 | — | ✅ | ✅ | ✅ |
| Deleted items are removed completely | gallery | KAN-28 | must | 8 | — | 🟡 | 🟡 | 🟡 |
| Gallery updates after deletion | gallery | KAN-28 | must | 3 | — | ✅ | 🟡 | ✅ |
| Gallery accessibility | gallery | KAN-28 | must | 3 | — | 🟡 | 🟡 | 🟡 |
| Start a new scan | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Scan session start states | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Pre-scan tips | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Automatic room capture on iPhone with LiDAR | room-scan | KAN-29 | must | 8 | — | — | ❌ | — |
| Guided corner capture on Android | room-scan | KAN-29 | must | 8 | — | ❌ | — | ❌ |
| Wall height in guided capture | room-scan | KAN-29 | must | 8 | — | ❌ | — | ❌ |
| Openings in guided capture | room-scan | KAN-29 | must | 8 | — | ❌ | — | ❌ |
| Scanning guidance hints | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Cancel scanning | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Scan interruption | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Scan result preview | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Unsaved result across backgrounding | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Restart scan | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Scan name | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Save scan on device | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| Saved scan content | room-scan | KAN-29 | must | 8 | — | ❌ | ❌ | ❌ |
| New design opens the AR session | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| AR session start states | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Start position step | ar-session-setup | KAN-30 | must | 6 | — | ✅ | ✅ | ✅ |
| Surroundings scan progress | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Looking away from the scan grid | ar-session-setup | KAN-30 | must | 6 | — | ✅ | ✅ | ✅ |
| Exit before the session is ready | ar-session-setup | KAN-30 | must | 6 | — | ✅ | ✅ | ✅ |
| Ready for placement state | ar-session-setup | KAN-30 | must | 6 | — | ✅ | ✅ | ✅ |
| Restore session start | ar-session-setup | KAN-30 | must | 11 | — | ❌ | ❌ | ❌ |
| Plan alignment session states | ar-session-setup | KAN-30 | must | 13 | — | ❌ | ❌ | ❌ |
| Tracking guidance hints | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Limited tracking in the editor | ar-session-setup | KAN-30 | must | 7a | — | ❌ | ❌ | ❌ |
| Start view snapshot stays private | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Backgrounding and returning to the AR session | ar-session-setup | KAN-30 | must | 6 | — | ✅ | 🟡 | ✅ |
| AR session failure | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| AR session failure while recording | ar-session-setup | KAN-30 | must | 10 | — | ❌ | ❌ | ❌ |
| Screen stays on during AR design sessions | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| AR session hints are accessible | ar-session-setup | KAN-30 | must | 6 | — | 🟡 | 🟡 | 🟡 |
| Floor plan screen | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan loading and error states | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan drawing | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Wall length labels | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Plan zoom, pan and rotation | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan metrics | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Closed wall outline | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Metrics units and rounding | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Surfaces list | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Objects list | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Details panel | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan is view-only | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan state across backgrounding | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Floor plan accessibility | floor-plan | KAN-31 | must | 9 | — | ❌ | ❌ | ❌ |
| Editor action panel | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Editor state survives interruptions | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Add a model from the catalog | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Placement reticle | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Placement surface by model type | ar-placement | KAN-32 | must | 7a | ❌ | ❌ | ❌ | ❌ |
| Confirm placement | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Cancel a pending model | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Select a placed model | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Move a placed model | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Rotate a placed model | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Item on item placement | item-stacking | — | must | — | ❌ | ❌ | ❌ | ❌ |
| Stacked items follow their base | item-stacking | — | must | — | — | ❌ | ❌ | ❌ |
| Delete a base with items | item-stacking | — | must | — | — | ❌ | ❌ | ❌ |
| Replace a base or a stacked item | item-stacking | — | must | — | — | ❌ | ❌ | ❌ |
| Stacked items are saved with the design | item-stacking | — | must | — | — | ❌ | ❌ | ❌ |
| Delete a selected model | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Replace a selected model | ar-placement | KAN-32 | must | 7b | — | ❌ | ❌ | ❌ |
| Models are shown at real-world scale | ar-placement | KAN-32 | must | 7a | ❌ | ❌ | ❌ | ❌ |
| Occlusion of placed models | ar-placement | KAN-32 | must | 7b | — | ❌ | ❌ | ❌ |
| Leave the editor | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Editor exit destination | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Editor actions for a design on a scan | ar-placement | KAN-32 | must | 13 | — | ❌ | ❌ | ❌ |
| Editor controls are accessible | ar-placement | KAN-32 | must | 7a | — | ❌ | ❌ | ❌ |
| Take a photo of the AR scene | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Captured media shows only the AR scene | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Start video recording | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Recording timer and duration limit | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Editor during recording | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Stop and save a video | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Recorded video preview | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Share a recorded video | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Recording interruption | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Storage space for media | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Media stays on the device | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Media capture controls are accessible | media-capture | KAN-33 | must | 10 | — | ❌ | ❌ | ❌ |
| Export PDF action | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| PDF generation state | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Share sheet | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| PDF generation errors | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Export interrupted | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| PDF document layout | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Whole plan in PDF | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| PDF metrics and units | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| PDF lists and pagination | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Exported file name | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Temporary export files | export | KAN-34 | must | 12 | — | ❌ | ❌ | ❌ |
| Save design action | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Design name | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Save design on device | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Save an opened design | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Unsaved changes of an opened design | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Saved design content | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Start place of a design | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Saving a design on a scan | design-persistence | KAN-35 | must | 13 | — | ❌ | ❌ | ❌ |
| Design after its scan is deleted | design-persistence | KAN-35 | must | 13 | — | ❌ | ❌ | ❌ |
| Design thumbnail | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Save failures | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Restore a saved design in AR | design-persistence | KAN-35 | must | 11 | ❌ | ❌ | ❌ | ❌ |
| Models missing on the device | design-persistence | KAN-35 | must | 11 | ❌ | ❌ | ❌ | ❌ |
| Models removed from the catalog | design-persistence | KAN-35 | must | 11 | ❌ | ❌ | ❌ | ❌ |
| Saved designs stay private on the device | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Save and restore are accessible | design-persistence | KAN-35 | must | 11 | — | ❌ | ❌ | ❌ |
| Create Design action on the plan | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Plan alignment when creating a design | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Marking plan corners | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Alignment mismatch | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Re-align with the plan | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Linked design content | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Restore a linked design | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Designs list on the plan | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Linked design furniture on the plan | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Return to the plan from the editor | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Deleting a scan with linked designs | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Unlinking designs on scan deletion | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Design whose scan is unavailable | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Plan alignment across interruptions | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Scan-design link accessibility | scan-design-link | KAN-36 | must | 13 | — | ❌ | ❌ | ❌ |
| Review request eligibility | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
| Review request moment | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
| One review request per app version | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
| System rating dialog only | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
| Review request without connection | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
| Review request by client | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | ❌ |
| Review request state stays private | engagement | KAN-37 | must | 14 | — | ❌ | ❌ | — |
