# Матриця паритету

Оновлює `qa` після кожного прогону E2E; першу версію створює `spec-analyst` у фазі 1. Правила — [docs/PROJECT.md](../PROJECT.md), розділ 13.

Позначки: ✅ проходить · 🟡 частково · ❌ не реалізовано · — не стосується.

| Функція | Spec | Тікет | Пріоритет | Бекенд | Android | Flutter iOS | Flutter Android |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Branded splash on cold start | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch data is loaded once per cold start | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch loading state | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch data cache | app-launch | KAN-19 | must | ❌ | ❌ | ❌ | ❌ |
| Launch data parts are validated independently | app-launch | KAN-19 | must | ❌ | ❌ | ❌ | ❌ |
| Launch error state without cached catalog | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch offline state without cached catalog | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Forced update blocks the app | app-launch | KAN-19 | must | ❌ | ❌ | ❌ | ❌ |
| Update action opens the store page | app-launch | KAN-19 | must | ❌ | ❌ | ❌ | ❌ |
| Soft update can be postponed | app-launch | KAN-19 | must | ❌ | ❌ | ❌ | ❌ |
| Version comparison | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch routing | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Onboarding is shown until completed | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch screens support large text | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Cached launch data is refreshed in session | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Connection state is tracked across the app | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection lost banner | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection restored banner | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection banners are accessible | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Failed loads show offline or error state | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Previously loaded data stays available offline | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Failed loads are retried after the connection is restored | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| User network actions give feedback while offline | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Interrupted downloads end in a retryable state | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| On-device features work without connection | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Permissions are requested only at the moment of need | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| The app requests only camera and gallery access | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Explanation precedes the first system request | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Repeated request after a denial follows platform rules | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Denied permission offers a way to Settings | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission blocked by policy is reported without Settings | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| AR and room scanning require only the camera | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Saving media to the gallery | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Video recording requires no microphone or screen recording consent | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission status is checked before every action | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Denied permission does not block unrelated features | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Minimum OS versions | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Phones only | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Portrait orientation only | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| On-device AR support detection | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| ARCore services install and update on Android | device-support | KAN-22 | must | — | ❌ | — | ❌ |
| AR requirement declared in stores | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Unsupported device state | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Designs mode on every supported device | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Scans mode availability | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Scan method by device capability | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Depth-dependent occlusion | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Lower-accuracy warning eligibility | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Consistent capability rules across clients | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Consent before data collection | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Consent can be changed later | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| No personal data in analytics and crash reports | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| No advertising identifier and no tracking | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Event naming | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Common user properties | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Error codes from a fixed list | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Event delivery without network | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Non-production builds are isolated | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Screen view events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Dialog events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Onboarding and user guide events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Gallery events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Room scan events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Floor plan export events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| AR session and design events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Plan alignment events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Design save events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| AR tracking hint events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Model catalog events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Model placement events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Media capture events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Permission events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Connectivity and engagement events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Crash reporting | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Non-fatal error reporting | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Externalized interface strings | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Fallback to English for unsupported languages | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Plural and parameterized strings | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Locale-aware number formatting | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Locale-aware date and time formatting | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Measurement system follows the device region | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Measurement display formats | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Locale-independent saved data | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Backend content language | localization | KAN-24 | must | ❌ | ❌ | ❌ | ❌ |
| Platform messages are not shown verbatim | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Exported documents follow locale rules | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| Layouts tolerate longer translations | localization | KAN-24 | must | — | ❌ | ❌ | ❌ |
| First-launch intro screen | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Intro video during onboarding | onboarding | KAN-25 | must | ❌ | ❌ | ❌ | ❌ |
| Usage tips confirmation completes onboarding | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Onboarding completion is recorded only on finish | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Lower-accuracy warning before the first AR session | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Editor basics tips are shown once | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Model editing tips are shown once | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Editor tips do not block the editor | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| One-time screens support large text | onboarding | KAN-25 | must | — | ❌ | ❌ | ❌ |
| Guide entry on the main screen | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide menu sections | user-guide | KAN-26 | must | ❌ | ❌ | ❌ | ❌ |
| Scans section follows scans mode availability | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide menu states | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide player navigation | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide video playback | user-guide | KAN-26 | must | ❌ | ❌ | ❌ | ❌ |
| Guide video advances to the next topic | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide full-screen video | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Guide video load failures | user-guide | KAN-26 | must | ❌ | ❌ | ❌ | ❌ |
| Guide screens are accessible | user-guide | KAN-26 | must | — | ❌ | ❌ | ❌ |
| Catalog content comes from launch data | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Catalog items without required data are hidden | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Catalog availability states | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Room selection | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Unavailable rooms and categories are shown as coming soon | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Category model list | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Tag filtering | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Applied tags are shown above the model grid | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Model is downloaded on first selection | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Model download failures are reported | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Downloaded models are cached on the device | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Model version updates | model-catalog | KAN-27 | must | ❌ | ❌ | ❌ | ❌ |
| Catalog entry and exit | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Model replacement selection | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Catalog screens are accessible | model-catalog | KAN-27 | must | — | ❌ | ❌ | ❌ |
| Gallery main screen | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Designs and Scans tabs | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Create actions on the main screen | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Gallery item card | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Grouping by date | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Gallery content loading | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Empty tab state | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Search by name | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| List and grid views | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Open a saved design | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Open a saved scan | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Selection mode | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Delete confirmation | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Deleted items are removed completely | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Gallery updates after deletion | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Gallery accessibility | gallery | KAN-28 | must | — | ❌ | ❌ | ❌ |
| Start a new scan | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Scan session start states | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Pre-scan tips | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Automatic room capture on iPhone with LiDAR | room-scan | KAN-29 | must | — | — | ❌ | — |
| Guided corner capture on Android | room-scan | KAN-29 | must | — | ❌ | — | ❌ |
| Wall height in guided capture | room-scan | KAN-29 | must | — | ❌ | — | ❌ |
| Openings in guided capture | room-scan | KAN-29 | must | — | ❌ | — | ❌ |
| Scanning guidance hints | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Cancel scanning | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Scan interruption | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Scan result preview | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Unsaved result across backgrounding | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Restart scan | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Scan name | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Save scan on device | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| Saved scan content | room-scan | KAN-29 | must | — | ❌ | ❌ | ❌ |
| New design opens the AR session | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| AR session start states | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Start position step | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Surroundings scan progress | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Looking away from the scan grid | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Exit before the session is ready | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Ready for placement state | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Restore session start | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Plan alignment session states | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Tracking guidance hints | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Limited tracking in the editor | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Start view snapshot stays private | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Backgrounding and returning to the AR session | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| AR session failure | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| AR session failure while recording | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Screen stays on during AR design sessions | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| AR session hints are accessible | ar-session-setup | KAN-30 | must | — | ❌ | ❌ | ❌ |
| Floor plan screen | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan loading and error states | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan drawing | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Wall length labels | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Plan zoom, pan and rotation | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan metrics | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Closed wall outline | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Metrics units and rounding | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Surfaces list | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Objects list | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Details panel | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan is view-only | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan state across backgrounding | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Floor plan accessibility | floor-plan | KAN-31 | must | — | ❌ | ❌ | ❌ |
| Editor action panel | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Editor state survives interruptions | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Add a model from the catalog | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Placement reticle | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Placement surface by model type | ar-placement | KAN-32 | must | ❌ | ❌ | ❌ | ❌ |
| Confirm placement | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Cancel a pending model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Select a placed model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Move a placed model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Rotate a placed model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Item on item placement | ar-placement | KAN-32 | must | ❌ | ❌ | ❌ | ❌ |
| Stacked items follow their base | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Delete a selected model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Replace a selected model | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Models are shown at real-world scale | ar-placement | KAN-32 | must | ❌ | ❌ | ❌ | ❌ |
| Occlusion of placed models | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Leave the editor | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Editor exit destination | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Editor actions for a design on a scan | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Editor controls are accessible | ar-placement | KAN-32 | must | — | ❌ | ❌ | ❌ |
| Take a photo of the AR scene | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Captured media shows only the AR scene | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Start video recording | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Recording timer and duration limit | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Editor during recording | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Stop and save a video | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Recorded video preview | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Share a recorded video | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Recording interruption | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Storage space for media | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Media stays on the device | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Media capture controls are accessible | media-capture | KAN-33 | must | — | ❌ | ❌ | ❌ |
| Export PDF action | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| PDF generation state | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Share sheet | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| PDF generation errors | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Export interrupted | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| PDF document layout | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Whole plan in PDF | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| PDF metrics and units | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| PDF lists and pagination | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Exported file name | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Temporary export files | export | KAN-34 | must | — | ❌ | ❌ | ❌ |
| Save design action | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Design name | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Save design on device | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Save an opened design | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Unsaved changes of an opened design | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Saved design content | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Saving a design on a scan | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Design after its scan is deleted | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Design thumbnail | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Save failures | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Restore a saved design in AR | design-persistence | KAN-35 | must | ❌ | ❌ | ❌ | ❌ |
| Models missing on the device | design-persistence | KAN-35 | must | ❌ | ❌ | ❌ | ❌ |
| Models removed from the catalog | design-persistence | KAN-35 | must | ❌ | ❌ | ❌ | ❌ |
| Saved designs stay private on the device | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Save and restore are accessible | design-persistence | KAN-35 | must | — | ❌ | ❌ | ❌ |
| Create Design action on the plan | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Plan alignment when creating a design | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Marking plan corners | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Alignment mismatch | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Re-align with the plan | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Linked design content | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Restore a linked design | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Designs list on the plan | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Linked design furniture on the plan | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Return to the plan from the editor | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Deleting a scan with linked designs | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Unlinking designs on scan deletion | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Design whose scan is unavailable | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Plan alignment across interruptions | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Scan-design link accessibility | scan-design-link | KAN-36 | must | — | ❌ | ❌ | ❌ |
| Review request eligibility | engagement | KAN-37 | must | — | ❌ | ❌ | — |
| Review request moment | engagement | KAN-37 | must | — | ❌ | ❌ | — |
| One review request per app version | engagement | KAN-37 | must | — | ❌ | ❌ | — |
| System rating dialog only | engagement | KAN-37 | must | — | ❌ | ❌ | — |
| Review request without connection | engagement | KAN-37 | must | — | ❌ | ❌ | — |
| Review request by client | engagement | KAN-37 | must | — | ❌ | ❌ | ❌ |
| Review request state stays private | engagement | KAN-37 | must | — | ❌ | ❌ | — |
