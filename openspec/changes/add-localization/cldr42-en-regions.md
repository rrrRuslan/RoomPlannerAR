# Формати чисел і дат за регіонами (CLDR 42)

Зафіксовані дані для вимог «Locale-aware number formatting» і «Locale-aware date and time formatting»: рішення техліда 2026-12-23, KAN-76. Регіон, якого тут немає (напр. `UA`), і відсутній регіон форматуються за `001`.

- Джерело: [CLDR, тег `release-42`](https://github.com/unicode-org/cldr/tree/release-42/common/main), файли `en_*.xml`; 106 регіонів. Локаль [`en_UA`](https://github.com/unicode-org/cldr/blob/release-48/common/main/en_UA.xml) є в `release-48`, у `release-42` її немає.
- У коді таблиця записана двічі: `flutter_app/lib/core/formats/cldr_en_data.dart` (генерує `flutter_app/tool/GenerateEnFormats.java`) і `CldrEnProfile.kt` у `android/core/ui`. Змінювати їх треба разом із цим файлом.
- Дата й час зʼєднуються шаблоном `{1} 'at' {0}`, де `{1}` дата, `{0}` час. Перед позначкою AM/PM стоїть вузький нерозривний пробіл (U+202F); «пробіл» у стовпці тисяч означає нерозривний пробіл (U+00A0).

| Регіони | Дата | 24 год | 12 год | Десятковий | Тисячі | Шаблон числа |
| --- | --- | --- | --- | --- | --- | --- |
| 001 150 AG AI AU BB BM BS CC CK CM CX CY DG DM ER FJ FK FM GB GD GG GH GI GM GY HK IM IO JE JM KE KI KN KY LC LR LS MG MO MS MT MU MW MY NA NF NG NR NU NZ PG PK PN PW RW SB SC SD SG SH SL SS SX SZ TC TK TO TT TV TZ UG VC VG VU WS ZM | `EEEE, d MMMM y` | `HH:mm` | `h:mm a`, am/pm | `.` | `,` | `#,##0.###` |
| AS BI GU MH MP PH PR UM US VI | `EEEE, MMMM d, y` | `HH:mm` | `h:mm a`, AM/PM | `.` | `,` | `#,##0.###` |
| AT BE DE NL SI | `EEEE, d MMMM y` | `HH:mm` | `h:mm a`, am/pm | `,` | `.` | `#,##0.###` |
| BW BZ ZW | `EEEE, dd MMMM y` | `HH:mm` | `h:mm a`, am/pm | `.` | `,` | `#,##0.###` |
| AE | `EEEE, d MMMM y` | `HH:mm` | `h:mm a`, AM/PM | `.` | `,` | `#,##0.###` |
| CA | `EEEE, MMMM d, y` | `HH:mm` | `h:mm a`, a.m./p.m. | `.` | `,` | `#,##0.###` |
| CH | `EEEE, d MMMM y` | `HH:mm` | `h:mm a`, am/pm | `.` | `’` | `#,##0.###` |
| DK | `EEEE, d MMMM y` | `HH.mm` | `h.mm a`, am/pm | `,` | `.` | `#,##0.###` |
| FI | `EEEE, d MMMM y` | `H.mm` | `h.mm a`, am/pm | `,` | пробіл | `#,##0.###` |
| IE | `EEEE d MMMM y` | `HH:mm` | `h:mm a`, a.m./p.m. | `.` | `,` | `#,##0.###` |
| IL | `EEEE, d MMMM y` | `H:mm` | `h:mm a`, am/pm | `.` | `,` | `#,##0.###` |
| IN | `EEEE, d MMMM, y` | `HH:mm` | `h:mm a`, am/pm | `.` | `,` | `#,##,##0.###` |
| MV | `EEEE d MMMM y` | `HH:mm` | `h:mm a`, am/pm | `.` | `,` | `#,##0.###` |
| SE | `EEEE, d MMMM y` | `HH:mm` | `h:mm a`, am/pm | `,` | пробіл | `#,##0.###` |
| ZA | `EEEE, dd MMMM y` | `HH:mm` | `h:mm a`, am/pm | `,` | пробіл | `#,##0.###` |
