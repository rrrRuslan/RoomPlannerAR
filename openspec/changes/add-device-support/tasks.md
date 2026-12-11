# Tasks

API-контракт не змінюється, тож задач для `architect` і `backend-dev` немає. Назви тестів містять `device-support` і назву вимоги. Тексти — за вимогами `localization`, події — за каталогом `analytics`. docs/PROJECT.md і CLAUDE.md модулів оновлює KAN-38 (ADR-009).

## 1. ar-dev: профіль можливостей пристрою

- [ ] 1.1 Android (`android/core/ar`): профіль можливостей (підтримка AR, Depth API, стан сервісів ARCore, методи сканування, оклюзія), без мережі там, де платформа дозволяє. Невідомий результат без мережі дає офлайн-стан, а не «не підтримується». Повторна перевірка перед кожним входом в AR, без кешування між входами. Перевірити unit-тестами вимог «On-device AR support detection» і «Scan method by device capability» з підробленими станами пристрою, зокрема сценарієм «Android without ARCore services cannot be checked offline»
- [ ] 1.2 Android (`android/core/ar`): встановлення й оновлення сервісів ARCore як послідовність подій для UI: згода, відмова, помилка, офлайн. Перевірити unit-тестами вимоги «ARCore services install and update on Android»
- [ ] 1.3 Android (`android/core/ar`): оклюзія лише з Depth API; при втраті глибини сесія триває без оклюзії. Перевірити unit-тестом вимоги «Depth-dependent occlusion» і ручним прогоном на пристрої з Depth API і без нього (adb-mcp)
- [ ] 1.4 Плагін AR-мосту, iOS: визначення LiDAR і AR-трекінгу; оклюзія лише з LiDAR, без оклюзії людьми на iPhone без LiDAR; передача профілю в Dart. Перевірити тестом плагіна на iPhone з LiDAR і без нього
- [ ] 1.5 Плагін AR-мосту, Android: той самий профіль і події встановлення ARCore з `android/core/ar` передаються в Dart як одне значення профілю за запитом, а не як окремі прапорці. Перевірити тестом плагіна, що для тих самих вхідних станів профіль збігається з нативним, а помилка читання профілю дає стан помилки
- [ ] 1.6 Ознака «попередження про нижчу точність підтверджено» зберігається локально на пристрої, на одне встановлення, і записується лише після підтвердження. Перевірити unit-тестами вимоги «Lower-accuracy warning eligibility» на Android і в плагіні iOS, зокрема сценарієм «App closed before acknowledgement»

## 2. android-dev: нативний застосунок

- [ ] 2.1 minSdk 29, лише портрет на всіх екранах, «AR Required» у маніфесті, розповсюдження лише на телефони. Перевірити зібраним маніфестом, Compose UI-тестом повороту на звичайних екранах і ручним прогоном повороту в AR-сесії на фізичному пристрої (adb-mcp)
- [ ] 2.2 Головний екран: вкладки Designs і Scans на всіх пристроях з ARCore; поки перевірка не завершилась, дії входу в AR показуються в стані завантаження. Перевірити Compose UI-тестами вимог «Designs mode on every supported device» і «Scans mode availability» з підробленим профілем
- [ ] 2.3 Екрани встановлення сервісів ARCore (завантаження, помилка, офлайн з «Retry», відмова) і «пристрій не підтримується». Перевірити Compose UI-тестами вимог «ARCore services install and update on Android», «On-device AR support detection» і «Unsupported device state» з підробленим профілем
- [ ] 2.4 Вибір методу сканування за профілем і перехід на кероване сканування, якщо автоматичне не стартувало. Перевірити UI-тестом вимоги «Scan method by device capability»
- [ ] 2.5 Виклик правила попередження перед першою AR-сесією на пристрої без Depth API. Перевірити UI-тестом вимоги «Lower-accuracy warning eligibility» з підробленим профілем

## 3. flutter-dev: Flutter-застосунок (iOS і Android)

- [ ] 3.1 iOS 17 і Android API 29; лише iPhone і телефони, лише портрет; вимога ARKit в iOS, «AR Required» в Android. Перевірити конфігурацією збірок, widget-тестом повороту на звичайних екранах і ручним прогоном повороту в AR-сесії на фізичних пристроях
- [ ] 3.2 Головний екран за профілем: на iPhone без LiDAR немає вкладки Scans, лічильника сканів і дій зі сканами. Перевірити widget-тестами вимог «Scans mode availability» і «Consistent capability rules across clients» з підробленим профілем
- [ ] 3.3 Стани встановлення ARCore, офлайн з «Retry», помилки, «пристрій не підтримується» і помилки читання профілю. Перевірити widget-тестами вимог «ARCore services install and update on Android», «On-device AR support detection», «Unsupported device state» і «Consistent capability rules across clients»
- [ ] 3.4 Правило одноразового попередження: потрібне на iPhone без LiDAR і Android без Depth API, позначається показаним лише після підтвердження. Рішення «потрібне / не потрібне» надається для екрана з `onboarding`; до його появи тестується окремо. Перевірити unit-тестом вимоги «Lower-accuracy warning eligibility»

## 4. qa: паритетні кейси

- [ ] 4.1 Паритетні кейси на фізичних пристроях з розділу 11.1 (Android з Depth API, Android без Depth API, iPhone з LiDAR) і на iPhone без LiDAR для вимог «On-device AR support detection», «ARCore services install and update on Android», «Designs mode on every supported device», «Scans mode availability», «Scan method by device capability», «Depth-dependent occlusion», «Lower-accuracy warning eligibility», «Consistent capability rules across clients» і «Portrait orientation only». Перевірити записом результатів прогону
- [ ] 4.2 Сценарії, які не відтворюються на реальних пристроях («iPhone without AR tracking support», «Android phone not capable of ARCore», «Unsupported result known on device offline»), і декларації в магазинах перевіряються unit- і widget-тестами з підробленим профілем та перевіркою конфігурації збірок («Minimum OS versions», «Phones only», «AR requirement declared in stores»). Перевірити, що кожен такий сценарій має тест із назвою вимоги
- [ ] 4.3 Кейс встановлення ARCore офлайн і з відмовою на Android-пристрої з видаленими сервісами ARCore (adb-mcp). Перевірити звітом прогону

## 5. docs-writer: матриця паритету

- [ ] 5.1 Оновити `docs/qa/parity-matrix.md` рядками вимог `device-support`. Перевірити, що кожна вимога дельти має рядок у матриці

## Workflow follow-up

- Архівувати зміну після merge в `main`, оновивши `CHANGELOG.md`.
