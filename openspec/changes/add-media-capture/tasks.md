# Tasks

Тікет: KAN-33. `openapi.yaml` не змінюється, бекенд не зачеплено: медіа лишаються на пристрої. Назви тестів — `mediaCapture_<requirementLowerCamel>_<scenario>`, напр. `mediaCapture_stopAndSaveAVideo_videoSavedOffline`. Тексти — з ресурсів (`localization`), події — з каталогу `analytics`, дозволи — за `permissions`.

## 1. architect

- [ ] 1.1 Параметри запису для всіх клієнтів: формат файлу, що відтворюють галереї iOS і Android, портрет, роздільна здатність, частота кадрів і фіксований бітрейт; з них — поріг вільного місця для 3 хв відео й запас на збереження під час запису; метадані фото й відео — лише дата створення, розміри, тривалість. Перевірка: значення в `docs/` або ADR, на них посилаються 3.x, 4.x, 5.x
- [ ] 1.2 Правки змерджених змін — KAN-41, PR #39 (координатор): в `analytics` — `video_recording_failed`, `recording_unavailable` у «Error codes from a fixed list», `reason` у `video_recording_stopped`; в `ar-session-setup` — «Limited tracking in the editor» (зупинка замість виходу) і «AR session failure» (результат збереження відео); в `ar-placement` — «Leave the editor» під час запису. Перевірка: PR #39 змерджено, клієнти беруть значення з каталогу

## 2. ui-designer

- [ ] 2.1 Макети: елементи керування записом (зупинка, фото, таймер), індикатор збереження, повідомлення «Photo saved», «Photo not saved», «Video recording could not start», «Recording stopped: 3-minute limit reached», «Recording stopped: not enough storage», «Not enough storage to record video», «Not enough storage to save photo», діалог «Video not saved», перегляд відео (завантаження, відтворення, повтор, «Share», «Done», «Can't play the video. It's saved to your gallery.»), «Video saved to your gallery» у стані збою сесії, запис і фото під час обмеженого трекінгу, банер зʼєднання поверх запису, найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Compose UI: елементи керування записом замість панелі редактора, таймер `mm:ss`, повідомлення, діалог «Video not saved», екран перегляду з «Share» і «Done», системне «назад» (зупинка під час запису, «Done» на перегляді), доступність. «Share» — системний вибір застосунку з content URI через `FileProvider` (`exported=false`, `grantUriPermissions`, вузький `<cache-path>`) і лише тимчасовим правом читання, без `file://`. Перевірка: Compose UI- і Roborazzi-тести `mediaCapture_startVideoRecording_*`, `mediaCapture_recordingTimerAndDurationLimit_*`, `mediaCapture_editorDuringRecording_*`, `mediaCapture_recordedVideoPreview_*`, `mediaCapture_shareARecordedVideo_*`, `mediaCapture_mediaCaptureControlsAreAccessible_*`
- [ ] 3.2 Логіка: збереження в галерею без дозволів (Android 10+), перевірка місця перед стартом і під час запису, зупинка й збереження при фоні, блокуванні й збої сесії (діалог перед станом помилки), «Try Again» / «Discard»; перегляд і «Share» беруть приватний файл, а не відео з галереї; файл видаляється після закриття перегляду, «Discard», при виході з редактора й на запуску; метадані за 1.1, лог без шляхів; стан перегляду переживає фон (`SavedStateHandle` — лише непрозорий ідентифікатор файлу, не шлях, без логування). Перевірка: тести `mediaCapture_takeAPhotoOfTheArScene_*`, `mediaCapture_stopAndSaveAVideo_*`, `mediaCapture_recordingInterruption_*`, `mediaCapture_storageSpaceForMedia_*`, `mediaCapture_mediaStaysOnTheDevice_*`

## 4. flutter-dev

- [ ] 4.1 Увесь UI для iOS і Android поверх AR-перегляду з плагіна AR-мосту: елементи керування записом, таймер, повідомлення, діалог «Video not saved», перегляд відео, «Share» (iOS — системне меню, Android — вибір застосунку з тими самими обмеженнями URI, що в 3.1), жест «назад» на iOS не закриває редактор, системне «назад» на Android, VoiceOver, TalkBack, найбільший шрифт. Перевірка: widget- і golden-тести з назвами 3.1
- [ ] 4.2 Стан (Riverpod без autoDispose на час редактора й перегляду): запис, збереження, «Try Again» / «Discard», переривання, нестача місця, доступ до галереї на iOS за `permissions` до старту запису; перегляд і «Share» з приватного файлу, видалення за 3.2; у стані — лише непрозорий ідентифікатор файлу, не шлях; лог без шляхів. Перевірка: тести з назвами 3.2

## 5. ar-dev

- [ ] 5.1 `android/core/ar`: кадр і відео з рендеру AR-сцени (камера й моделі, без інтерфейсу), без звуку й системного запису екрана, за параметрами 1.1; сигнали «запис почато», «помилка старту», «місце закінчилося», зупинка при паузі сесії. Перевірка: інструментальні тести `mediaCapture_capturedMediaShowsOnlyTheArScene_*` (відео без звукової доріжки, без елементів інтерфейсу) на фізичному пристрої
- [ ] 5.2 Плагін AR-мосту, iOS: те саме на ARKit без системного запису екрана й мікрофона; запис в Android-частині — з `android/core/ar`. Перевірка: тести плагіна з назвами 5.1 і `mediaCapture_recordingInterruption_iosIncomingCallWhileRecording`

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/media-capture.md` на фізичних iPhone і Android: фото, відео до ліміту, фото під час запису, фон, блокування, дзвінок, збій сесії, повна памʼять, офлайн, перевірка кадру й метаданих у галереї. Перевірка: звіт прогону
- [ ] 6.2 Рядки `media-capture` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-33

## Залежності й блокери

- `ar-placement` («Editor action panel») і `ar-session-setup` («Limited tracking in the editor», «Backgrounding and returning to the AR session», «AR session failure») блокують 3.x, 4.x, 5.x.
- `permissions` («Saving media to the gallery», «Video recording requires no microphone or screen recording consent») блокує 3.2, 4.2, 5.x.
- 1.1 блокує 3.2, 4.2, 5.x; KAN-41 (1.2) блокує 3.x, 4.x у частині подій, обмеженого трекінгу й «назад».
- ADR-006 цю зміну не блокує.

## Відкриті питання

- Що робить системне «назад» на Android у діалозі «Video not saved» і чи надсилається тоді `dialog_action` з `action` = `dismiss`? `analytics` описує лише «Try Again» і «Discard». Вирішити до задачі 3.1.
