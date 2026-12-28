<p align="center">
  <img src="TMessagesProj/src/main/res-appicons/mipmap-xxxhdpi/ic_launcher.webp" width="96" alt="exteraLight">
</p>

<h1 align="center">exteraLight</h1>

<p align="center">
  Android Telegram-клиент на базе <a href="https://github.com/exteraSquad/exteraGram">exteraGram</a> (13.2.2) и <a href="https://github.com/DrKLO/Telegram">Telegram for Android</a> с переработанным интерфейсом <strong>Material Design 3 Expressive</strong>, функциями <strong>AyuLight</strong> и встроенным Rust-ядром прокси <strong>Monarch v0.5.0</strong>.
</p>

<p align="center">
  <a href="https://github.com/ausl0ser/exteraLight/releases/latest"><img src="https://img.shields.io/badge/Версия-5.0%20Scorch-1B6B4A.svg" alt="Версия"></a>
  <img src="https://img.shields.io/badge/Telegram-13.2.2-103728.svg" alt="Telegram 13.2.2">
  <img src="https://img.shields.io/badge/Monarch-v0.5.0-0E3325.svg" alt="Monarch v0.5.0">
  <a href="LICENSE"><img src="https://img.shields.io/badge/Лицензия-GPL--3.0-orange.svg" alt="Лицензия"></a>
  <a href="https://rel1ght.ru"><img src="https://img.shields.io/badge/Сайт-rel1ght.ru-2E7D5B.svg" alt="Сайт"></a>
</p>

> **Важно:** `exteraLight` — это форк [exteraGram](https://github.com/exteraSquad/exteraGram), а не отдельный форк Telegram. Пожалуйста, соблюдайте лицензию GPLv3 и дополнительные условия использования `exteraGram` и `Telegram`.

---

## Что есть в `v5.0 Scorch`

- **Интерфейс Material Design 3 Expressive**: экраны на Jetpack Compose с `MaterialExpressiveTheme`, адаптивная палитра Monet и иерархия AMOLED-поверхностей, тактильные нажатия, морфинг форм аватаров, менеджер кастомных шрифтов Google Fonts, **Chip Folders**, **Modular Sections** и **Визуальная студия** с живыми превью.
- **Встроенное прокси-ядро Monarch v0.5.0 (Rust)**: лёгкий локальный SOCKS5/HTTP-прокси (`liblightbox.so`, выравнивание ELF 16 КБ, без `VpnService`/TUN):
  - **VLESS** (`REALITY` с `X25519MLKEM768`, `CertificateVerify`, `XTLS Vision`, `WS`, `HTTPUpgrade`, `gRPC`, `H2`, `XHTTP` + `XMUX` + `downloadSettings`, `TLS Fragment`);
  - **Hysteria2** (QUIC/BBR, Salamander obfs, port hopping `mport`/`server_ports`, `pinSHA256`, настраиваемый `alpn`);
  - **WireGuard и AmneziaWG 1.5/2.0** (`S3`/`S4`, диапазоны `H1`–`H4`, CPS-пакеты `I1`–`I5`, окно anti-replay на 8192 пакета, сканер WARP-эндпоинтов);
  - **MASQUE** (`CONNECT-IP` с fallback H3 → H2) и встроенный пул ретрансляторов **TGWS**;
  - **Устойчивость мобильной сети**: `TCP_USER_TIMEOUT`, H2 `PING` keepalive, неблокирующий `reset_connections()`, DoT + staggered UDP DNS с негативным кэшем, поддержка IPv6/NAT64/CLAT, debounce для `NetworkCallback`, восстановление после Android Doze и авто-переключение (auto-failover) с резервными URL проверки.
- **AyuLight**: режим призрака с таймером и исключениями по чатам/папкам, сохранение удалённых сообщений и история правок (с word-level diff), перенос локальной базы и `BotPrivacyRouter` (изоляция ботов и Mini Apps на отдельный аккаунт).
- **Медиа, речь и утилиты**: встроенный **просмотрщик документов** (текст/код с автоопределением кодировки), тексты песен с синхронизацией по словам/строкам, текущий трек в био, офлайн-распознавание речи через Android STT (API 33+) с fallback на Vosk, встроенный `=`-калькулятор, конвертер валют/единиц/часовых поясов и подсветки.
- **Безопасность и приватность**: аудит Python-плагинов (`audit_gate.py`: `sys.addaudithook` + AST/zip-сканер), Safe Mode и `PluginsWatchdog`, защита путей `InternalPathGuard`, зашифрованные бэкапы `.elbak` (PBKDF2 + AES-256-GCM) и отключённая телеметрия Firebase Crashlytics / Analytics.

---

## Редакции

| Вариант | Что внутри | Архитектуры (ABI) |
| --- | --- | --- |
| `full` | Полный клиент с Python-плагинами и SDK | `armeabi-v7a`, `arm64-v8a` |
| `lite` | Клиент без Python-плагинов и хуков | `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64` |

---

## Сборка из исходников

### Требования

- **JDK 17** и **Android SDK 36**
- **Android NDK `29.0.14206865`**
- **Python 3.11** (для `full`-сборок: `python3.11` в `PATH` или `python.build` в `local.properties`)
- *(Опционально, для пересборки `liblightbox.so`)* тулчейн **Rust** с таргетами `aarch64-linux-android` и `armv7-linux-androideabi`

### Шаги

1. Клонируйте репозиторий вместе с сабмодулями:
   ```bash
   git clone --recursive --shallow-submodules https://github.com/ausl0ser/exteraLight.git
   ```
   (Либо выполните `git submodule update --init --recursive --depth=1` после клонирования.)
2. Создайте файл `API_KEYS` в корне репозитория (не коммитьте его):
   ```properties
   APP_ID = 123456
   APP_HASH = "abcdef0123456789abcdef0123456789"
   MAPS_V2_API = your-google-maps-key

   SIGNING_KEY_PASSWORD = key-password
   SIGNING_KEY_ALIAS = key-alias
   SIGNING_KEY_STORE_PASSWORD = keystore-password
   ```
   Свои `APP_ID` и `APP_HASH` можно получить на <https://core.telegram.org/api/obtaining_api_id>.
3. Создайте собственный ключ подписи и сохраните его как `TMessagesProj/config/exteraGram.jks`.
4. Замените `TMessagesProj/google-services.json` на конфигурацию своего Firebase-проекта (под ваш `APP_PACKAGE` из `gradle.properties` и SHA-1 сертификата подписи).
5. Запустите сборку release APK:
   ```bash
   ./gradlew :TMessagesProj:assembleFullArm64Release
   ```
   Готовый APK появится в:
   `TMessagesProj/build/outputs/apk/fullArm64/release/exteraLight-5.0-scorch-full-arm64-v8a-*.apk`

---

## Благодарности и атрибуция

- **[exteraGram](https://github.com/exteraSquad/exteraGram)** — базовый клиент, система Python-плагинов и фундамент Material You
- **[Telegram for Android](https://github.com/DrKLO/Telegram)** — оригинальный клиент
- **[Catogram](https://github.com/Catogram/Catogram)**, **[Nekogram](https://gitlab.com/Nekogram/Nekogram)**, **[OwlGram](https://github.com/OwlGramDev/OwlGram)**

## Лицензия

[GNU General Public License v3.0 или новее](LICENSE) с [дополнительными условиями](ADDITIONAL_TERMS.md) об атрибуции и использовании имени и логотипа `exteraGram`.
