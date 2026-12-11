# Матриця паритету

Оновлює `qa` після кожного прогону E2E; першу версію створює `spec-analyst` у фазі 1. Правила — [docs/PROJECT.md](../PROJECT.md), розділ 13.

Позначки: ✅ проходить · 🟡 частково · ❌ не реалізовано · — не стосується.

| Функція | Spec | Тікет | Пріоритет | Бекенд | Android | Flutter iOS | Flutter Android |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Branded splash on cold start | app-launch | KAN-19 | should | — | ❌ | ❌ | ❌ |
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
| Launch texts come from localization resources | app-launch | KAN-19 | must | — | ❌ | ❌ | ❌ |
| Launch screens are portrait on phones | app-launch | KAN-19 | should | — | ❌ | ❌ | ❌ |
| Connection state is tracked across the app | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection lost banner | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection restored banner | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Connection banners are accessible | connectivity | KAN-20 | should | — | ❌ | ❌ | ❌ |
| Failed loads show offline or error state | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Previously loaded data stays available offline | connectivity | KAN-20 | should | — | ❌ | ❌ | ❌ |
| Failed loads are retried after the connection is restored | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| User network actions give feedback while offline | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Interrupted downloads end in a retryable state | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| On-device features work without connection | connectivity | KAN-20 | must | — | ❌ | ❌ | ❌ |
| Permissions requested only at the moment of need | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Explanation precedes the first system request | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Repeated request after a denial follows platform rules | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Denied permission offers a way to Settings | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission blocked by policy is reported without Settings | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| AR and room scanning require only the camera | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Saving media to the gallery | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Video recording does not depend on the microphone | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Screen recording consent | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission status is checked before every action | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Denied permission does not block unrelated features | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission texts come from English resources | permissions | KAN-21 | must | — | ❌ | ❌ | ❌ |
| Permission outcomes are recorded in analytics | permissions | KAN-21 | should | — | ❌ | ❌ | ❌ |
| On-device AR support detection | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| ARCore services install and update on Android | device-support | KAN-22 | must | — | ❌ | — | ❌ |
| Unsupported device state | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Designs mode on every supported device | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Scans mode availability | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Scan method by device capability | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Depth-dependent occlusion and physics | device-support | KAN-22 | should | — | ❌ | ❌ | ❌ |
| Lower-accuracy warning eligibility | device-support | KAN-22 | must | — | — | ❌ | — |
| Consistent capability rules across clients | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Minimum OS versions | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Phones only | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Portrait orientation only | device-support | KAN-22 | must | — | ❌ | ❌ | ❌ |
| Consent before data collection | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Consent can be changed later | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| No personal data in analytics and crash reports | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| No advertising identifier and no tracking | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Event naming | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Common user properties | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Error codes from a fixed list | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Event delivery without network | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Non-production builds are isolated | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Screen view events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Dialog events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Onboarding and user guide events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Gallery events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Room scan events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Floor plan export events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| AR session and design events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Model catalog events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Model placement events | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Media capture events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Permission events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Connectivity and engagement events | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
| Crash reporting | analytics | KAN-23 | must | — | ❌ | ❌ | ❌ |
| Non-fatal error reporting | analytics | KAN-23 | should | — | ❌ | ❌ | ❌ |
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
| Layouts tolerate longer translations | localization | KAN-24 | should | — | ❌ | ❌ | ❌ |
