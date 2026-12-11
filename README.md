# EnderChest — локальный менеджер паролей (курсовой проект)

> **Курсовая работа** по дисциплине «Разработка защищённых сетевых приложений»,
> СПбГУТ, кафедра защищённых систем связи (ЗСС). **Тема №9:** менеджер паролей.
> **Руководитель:** Цветков А. Ю. **Автор:** Алексеев И. А., группа ИБ-2514.


| Параметр | Значение |
|---|---|
| Сборка | `gradlew.bat build` — **BUILD SUCCESSFUL** |
| Тесты | **158 тестов, 17 тестовых классов, 0 падений, 0 пропусков** |
| Java | 21 или новее, достаточно JRE (проверено на 21.0.13.1) |
| Запуск | `EnderChest.bat` (Windows), `./EnderChest.sh` (Linux, macOS), вручную `java -jar EnderChest-1.0.2.jar` |
| Документация | `build/docs/javadoc/index.html` |
| UML | `docs/diagrams/*.png` (+ исходники `*.puml`) |
| Репозиторий | https://github.com/Seinydp/enderchest-password-manager |
| Готовая сборка | [Release v1.0.2](https://github.com/Seinydp/enderchest-password-manager/releases/tag/v1.0.2): `EnderChest-1.0.2-universal.tar.gz` и `.zip` (Windows, Linux, macOS) |

---

## 1. Возможности

* Регистрация и вход по мастер-паролю; мастер-пароль в базе не хранится — только
  PBKDF2-хеш и соль.
* Хранилище записей (сервис, логин, пароль, адрес сайта, комментарий, режим хранения).
* **Шесть режимов хранения секрета** — PLAIN, Base64, MD5 + соль, шифр Фейстеля,
  PBKDF2 + соль, AES-256-GCM (подробности в разделе 4).
* Список записей с поиском по сервису/логину/URL/комментарию и фильтром по режиму.
* Показ пароля по требованию, копирование в буфер обмена с автоочисткой через 30 с,
  проверка пароля для необратимых режимов (MD5, PBKDF2).
* Добавление, редактирование и удаление записей (удаление — с подтверждением).
* Смена мастер-пароля с перешифрованием записей в режимах AES-256-GCM и Фейстеля
  в одной транзакции и обязательным повторным входом.
* Тема JavaFX в стиле Minecraft (пиксель-шрифты, каменные кнопки, инвентарь), горячие клавиши, всплывающие уведомления, аккуратная обработка
  ошибок без падений приложения.
* Журналирование в `~/.securevault/logs/securevault.log` (Log4j2) без секретов в логах.

---

## 2. Стек

* Java 21 LTS, Gradle 8.8 (wrapper), JavaFX 21.0.5 (`javafx.controls`, `javafx.fxml`);
* SQLite (`org.xerial:sqlite-jdbc:3.46.1.3`), чистый JDBC, без ORM;
* Log4j2 2.24.3, JUnit 5.11.4, `java.security` (JCA) — PBKDF2, AES-GCM, MD5, SecureRandom;
* FXML + CSS для представления, Stream API в бизнес-логике, JavaDoc на всех классах.

---

## 3. Сборка и запуск

### 3.1. Требования

Для запуска готового дистрибутива нужна **Java 21 или новее**; полноценный JDK не
обязателен — достаточно JRE. Команды установки:

| Система | Команда |
|---|---|
| Windows | `winget install EclipseAdoptium.Temurin.21.JRE` |
| Arch / Omarchy | `sudo pacman -S jdk21-openjdk` |
| Debian / Ubuntu | `sudo apt install openjdk-21-jre` |
| Fedora | `sudo dnf install java-21-openjdk` |
| macOS | `brew install openjdk@21` |

Проверить установку: `java -version` — в выводе должно быть `21` или больше.
Для сборки из исходников дополнительно нужен JDK 21 (Gradle-плагин JavaFX работает
и на JRE, но компилятор берётся из JDK).

### 3.2. Сборка

```bat
gradlew.bat clean build
```

Задача `build` выполняет: компиляцию, **158 тестов**, сборку исполняемого JAR,
копирование runtime-зависимостей в `build/libs/lib`, **универсальный дистрибутив
`build/dist/EnderChest`**, два архива (`-universal.zip` и `-universal.tar.gz`) и
генерацию JavaDoc HTML.

Отдельные задачи:

```bat
gradlew.bat test                       :: только тесты
gradlew.bat javadocHtml                :: только JavaDoc HTML (build/docs/javadoc)
gradlew.bat dist                       :: каталог дистрибутива build/dist/EnderChest
gradlew.bat universalZip               :: архив zip этого каталога
gradlew.bat universalTar               :: архив tar.gz этого каталога
gradlew.bat run                        :: запуск из исходников (JavaFX-плагин)
```

### 3.3. Запуск

Три равноправных способа, все работают **из любого рабочего каталога**:

```bat
EnderChest.bat                                         :: Windows
./EnderChest.sh                                        :: Linux, macOS (или: sh EnderChest.sh)
java -jar build\dist\EnderChest\EnderChest-1.0.2.jar  :: вручную
```

Скрипты переходят в свой каталог, находят Java (`JAVA_HOME`, затем `PATH`), проверяют
версию и запускают JAR; при отсутствии Java печатают команды установки из раздела 3.1.

**Как устроен запуск.** В манифесте JAR остались только общие библиотеки из `lib/`
(SQLite JDBC, Log4j2). JavaFX туда не попадает: его нативные библиотеки различаются
между системами, и «универсальный» class-path загрузил бы чужой код. Класс
`ru.securevault.Main` (Main-Class) определяет `os.name`/`os.arch`, находит рядом с JAR
каталог `lib-win`, `lib-linux`, `lib-mac` или `lib-mac-aarch64` и перезапускает приложение
в дочерней JVM:

```bat
java --module-path lib-linux --add-modules javafx.controls,javafx.fxml ^
     -cp EnderChest-1.0.2.jar:lib/* ru.securevault.AppMain
```

Отсюда два следствия: `java -jar` работает одинаково на всех поддерживаемых системах, а
предупреждение `Unsupported JavaFX configuration: classes were loaded from unnamed module`
исчезает — JavaFX приходит модулями. Если JavaFX уже есть в class-path (IDE, `gradlew run`),
приложение стартует в текущем процессе без перезапуска. При убийстве лаунчера дочерний
процесс завершается вместе с ним (shutdown hook).

Если Java старше 21 или каталог `lib-*` рядом с JAR отсутствует, лаунчер печатает
понятное сообщение (какая система определена, какие каталоги найдены) и завершается
с кодом 1, без стектрейса.

База данных и журналы создаются автоматически:

* БД: `~/.securevault/securevault.db` (путь можно переопределить:
  `java "-Dsecurevault.database.path=D:\path\vault.db" -jar EnderChest-1.0.2.jar`);
* журнал: `~/.securevault/logs/securevault.log`.

### 3.4. Готовый дистрибутив

`gradlew.bat dist` собирает каталог, который можно скопировать и запустить, а задачи
`universalZip` и `universalTar` упаковывают его в два архива с одинаковым содержимым:

```
build/dist/EnderChest/
├── EnderChest-1.0.2.jar
├── lib/                SQLite JDBC, Log4j2 (общие библиотеки)
├── lib-win/            JavaFX для Windows
├── lib-linux/          JavaFX для Linux (x86-64)
├── lib-mac/            JavaFX для macOS (Intel)
├── lib-mac-aarch64/    JavaFX для macOS (Apple Silicon)
├── EnderChest.bat      запуск для Windows (окончания строк CRLF)
├── EnderChest.sh       запуск для Linux и macOS (окончания строк LF, режим 755)
└── README.txt
build/dist/EnderChest-1.0.2-universal.zip     — тот же каталог архивом (≈45 МБ)
build/dist/EnderChest-1.0.2-universal.tar.gz  — он же для Linux и macOS
```

Архивы собираются штатными задачами `Zip` и `Tar`, поэтому права в них сохраняются:
`EnderChest.sh` записан с режимом `rwxr-xr-x`, остальные файлы — `rw-r--r--`, каталоги —
`rwxr-xr-x`. **На Linux и macOS скачивайте `.tar.gz`**: при распаковке zip права иногда
теряются, и тогда нужен `chmod +x EnderChest.sh` либо запуск `sh EnderChest.sh`.

Готовый архив без сборки: [Release v1.0.2](https://github.com/Seinydp/enderchest-password-manager/releases/tag/v1.0.2)
(`EnderChest-1.0.2-universal.tar.gz` и `.zip` — Windows, Linux и macOS, включая Apple
Silicon; внутри `EnderChest-1.0.2.jar` и библиотеки всех четырёх платформ).
Релиз [v1.0.1](https://github.com/Seinydp/enderchest-password-manager/releases/tag/v1.0.1)
содержал ошибку упаковки: в манифесте был жёстко прописан `lib-win`, а `EnderChest.sh`
попадал в архив без бита исполнения, поэтому на Linux и macOS он не запускался. Для
Linux и macOS используйте v1.0.2.

### 3.5. Linux и macOS: Wayland, XWayland, кэш JavaFX

JavaFX 21 рисует окно через X11. На Wayland-сессиях (Hyprland, Sway, GNOME Wayland,
KDE Plasma Wayland) приложение работает через **XWayland**:

* нужен пакет `xorg-xwayland` (Arch: `sudo pacman -S xorg-xwayland`; Debian/Ubuntu:
  `sudo apt install xwayland`; Fedora: `sudo dnf install xorg-xwayland`);
* переменная `DISPLAY` должна быть задана — её выставляет сам композитор, когда XWayland
  запущен. Если `XDG_SESSION_TYPE=wayland`, а `DISPLAY` пуст, `EnderChest.sh` печатает
  подсказку об этом и всё равно пробует запустить приложение;
* JavaFX распаковывает нативные библиотеки в `~/.openjfx/cache` — каталог должен быть
  доступен на запись. В песочницах с read-only `HOME` (или при запуске от другого
  пользователя) задайте `-Djava.io.tmpdir` и доступный `HOME`, иначе JavaFX не сможет
  подготовить библиотеки.

На X11-сессиях и в Windows дополнительных действий не требуется.

### 3.6. Проверка на разных платформах

В репозитории настроен GitHub Actions (`.github/workflows/build.yml`): при каждом
push и pull request задача `build` выполняется на **ubuntu-latest**, **windows-latest** и
**macos-latest** с JDK 21 (Temurin). На каждом прогоне запускаются все 158 тестов,
собирается дистрибутив и JavaDoc, а отчёты JUnit и архивы дистрибутива прикладываются
к прогону как артефакты. Это единственный способ проверить macOS без собственного Mac.

Дополнительно запуск проверялся на Linux (контейнер Debian с JDK 21, Xvfb вместо
XWayland) и на Windows 11: `java -jar` из постороннего каталога, `./EnderChest.sh`,
закрытие окна с кодом 0, отсутствие предупреждения про unnamed module.
Реальная проверка на Arch/Hyprland — на стороне пользователя.

### 3.7. Демонстрационные данные

В каталоге `build/demo` лежит база с пользователем **alice** и мастер-паролем
**`Vault!Master1`**, содержащая 7 записей во всех шести режимах:

```bat
java "-Dsecurevault.database.path=build\demo\securevault.db" -jar build\dist\EnderChest\EnderChest-1.0.2.jar
```

---

## 4. Режимы хранения секрета

| Режим | Обратимый | Что попадает в БД | Назначение |
|---|---|---|---|
| **PLAIN** | да | пароль как есть | демонстрация «нулевой» защиты |
| **BASE64** | да | `Base64(пароль)` | кодирование ≠ шифрование |
| **MD5 + соль** | **нет** | `MD5(соль ‖ пароль)`, соль 16 байт | показать необратимый, но устаревший хеш |
| **Фейстель** | да | шифротекст 8-байтовыми блоками, CBC, PKCS#7 | учебная сеть Фейстеля (16 раундов) |
| **PBKDF2 + соль** | **нет** | `PBKDF2-HMAC-SHA256(пароль, соль, 120 000)` | современный необратимый хеш |
| **AES-256-GCM** | да | `nonce(12) ‖ ciphertext+tag(128)` | основной рекомендуемый режим |

### 4.1. Ключевые решения

* **Ключ шифрования не хранится.** Ключ AES-256 и ключ Фейстеля выводятся из
  мастер-пароля: `PBKDF2WithHmacSHA256`, 210 000 итераций, 256 бит, соль 16 байт.
* **Разделение доменов.** Соль узла шифрования отличается от соли хеша мастер-пароля:
  `SHA-256(salt ‖ "SecureVault-KEK-v1")` (и отдельный домен для Фейстеля), поэтому один и
  тот же пароль не даёт одинаковых ключей в разных назначениях.
* **AES-256-GCM:** случайный `nonce` 12 байт на каждую запись, тег 128 бит,
  `AAD = "SecureVault|v1|AES_GCM|uid=<userId>"` — привязка шифротекста к пользователю;
  подмена данных обнаруживается при расшифровании (`AEADBadTagException` → `CryptoException`).
* **MD5** — только для демонстрации; для мастер-пароля не используется.
* **Соль** генерируется `SecureRandom` и хранится рядом с шифротекстом (это безопасно).
* **Пароли не логируются:** `toString()` моделей маскирует секреты, в журнал пишутся
  только идентификаторы и имена сервисов. Массивы `char[]` с паролем обнуляются после
  использования.

### 4.2. Принятые решения по заданию

* Режим хранения (PLAIN, Base64, MD5 + соль, Фейстель, PBKDF2 + соль, AES-GCM) выбирается
  пользователем **для каждой записи отдельно**; мастер-пароль при этом всегда хранится как
  PBKDF2-хеш со случайной солью и никогда не сохраняется в открытом виде.
* Ключи шифрования **не хранятся**: они выводятся из мастер-пароля через PBKDF2 с солью
  пользователя, существуют только в памяти во время сессии и потому известны лишь приложению.
* MD5 и PBKDF2 необратимы, поэтому для них предусмотрена «проверка пароля», а не показ.
* Оговорки, которые важны для защиты: Base64 — это кодирование, а не шифрование; MD5 устарел
  и годится лишь для демонстрации; сеть Фейстеля — учебная реализация, а не промышленный
  стандарт.

---

## 5. Схема базы данных

SQLite, версионирование через `PRAGMA user_version` (`DatabaseMigrator`, миграция v1).

```sql
CREATE TABLE users (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    username      TEXT    NOT NULL COLLATE NOCASE UNIQUE,
    password_hash TEXT    NOT NULL,
    password_salt TEXT    NOT NULL,
    created_at    TEXT    NOT NULL
);

CREATE TABLE vault_entries (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id       INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    service_name  TEXT    NOT NULL,
    login         TEXT    NOT NULL,
    password_data TEXT    NOT NULL,
    website_url   TEXT,
    notes         TEXT,
    storage_mode  TEXT    NOT NULL,   -- CHECK: один из шести кодов
    salt          TEXT,
    nonce         TEXT,
    created_at    TEXT    NOT NULL,
    updated_at    TEXT    NOT NULL,
    CONSTRAINT ck_vault_service_name CHECK (length(trim(service_name)) > 0)
);

CREATE INDEX idx_vault_entries_user_id      ON vault_entries (user_id);
CREATE INDEX idx_vault_entries_user_service ON vault_entries (user_id, service_name);
```

Дополнительно при открытии соединения включаются `PRAGMA foreign_keys = ON` и
`busy_timeout`; все изменения, затрагивающие несколько строк (смена мастер-пароля),
выполняются в транзакции (`DatabaseManager.inTransaction`).

---

## 6. Архитектура

Слоистая архитектура, зависимости направлены только «вниз»; контроллеры не содержат
бизнес-логики — они вызывают сервисы и раскладывают результат по элементам FXML.

```
ru.securevault
├── Main, SecureVaultApp        — точка входа и композиционный корень (DI вручную)
├── config      AppConfig (properties + валидация), LoggingConfig (Log4j2)
├── model       User, VaultEntry, VaultEntryDraft, StorageMode
├── database    DatabaseManager (JDBC, транзакции), DatabaseMigrator, TransactionWork
├── repository  UserRepository, VaultRepository (SQL, PreparedStatement)
├── crypto      CryptoService (фасад), PasswordHasher, KeyDerivation, AesGcmCrypto,
│               FeistelCipher, Md5Hasher, Base64Encoder, ProtectedValue
├── service     AuthService, VaultService, ValidationService, Session
├── controller  AppContext (навигация, «контекст приложения»), LoginController,
│               RegisterController, MainController, EntryFormController, SettingsController
├── util        ViewLoader, Dialogs, ClipboardUtil, TimeFormats
└── exception   SecureVaultException и 7 наследников (валидация, аутентификация,
                дубликат логина, криптография, доступ к данным, отсутствие сущности,
                конфигурация)
```

Зависимости передаются через конструкторы; `AppContext` — единая точка навигации между
окнами и владелец `AuthService`/`VaultService`. Подробности — в
[диаграмме классов](docs/diagrams/EnderChest-class-diagram.png) и
[диаграмме компонентов](docs/diagrams/EnderChest-architecture.png).

---

## 7. Интерфейс

Оформление стилизовано под **Minecraft Java Edition 1.14.4**: пиксельная типографика,
каменные кнопки с чёрными рамками, инвентарные ячейки, размытый игровой фон и акценты
сундука Края (тёмная бирюза, фиолетовый, зелёный).

| Окно (FXML) | Класс контроллера | Назначение |
|---|---|---|
| `login.fxml` | `LoginController` | вход по логину и мастер-паролю |
| `register.fxml` | `RegisterController` | регистрация, индикатор стойкости пароля |
| `main.fxml` | `MainController` | **инвентарь записей** (сетка ячеек), поиск, фильтр, панель деталей |
| `entry-form.fxml` | `EntryFormController` | **одна форма для добавления и редактирования** (режим задаётся при открытии), выбор режима хранения |
| `settings.fxml` | `SettingsController` | параметры криптографии, смена мастер-пароля |

Итого шесть окон из задания: вход, регистрация, основное окно хранилища, добавление
записи, редактирование записи (та же FXML-форма в другом режиме) и настройки защиты.

Реализовано в интерфейсе: инвентарь с ячейками, поиск с живым фильтром, фильтр по
режиму, показ/скрытие пароля, копирование в буфер с автоочисткой, уведомления (toast),
подтверждение удаления, диалоги ошибок, выход из хранилища, горячие клавиши
`Ctrl+F` (поиск), `Ctrl+N` (добавить), `Ctrl+E` (изменить), `Ctrl+D` (удалить),
`Ctrl+L` (выход), `Enter` — сохранить в форме, `Esc` — отмена, стрелки и `Enter` —
навигация и редактирование по ячейкам инвентаря.

### 7.1. Дизайн-система EnderChest

| Элемент | Реализация |
|---|---|
| Шрифт | `Minecraft Rus` (`view/fonts/MinecraftRus.ttf`, файл предоставлен автором проекта) — единственное семейство для всего интерфейса, кириллица + латиница; грузится через `Font.loadFont` в статическом блоке `ViewLoader` до разбора CSS, поэтому `-fx-font-family: "Minecraft Rus"` работает во всех окнах |
| Фон приложения | оригинальный размытый ночной пейзаж `view/img/bg-world.png` (1600×900, `cover`) с затемнением и виньеткой |
| Кнопки | каменный вертикальный градиент + пиксельная текстура `view/img/stone-tex.png`, рамка 2 px чёрная, `radius = 0`; состояния `hover`/`pressed`/`disabled` |
| Акценты | бирюза `#2ff0c8`, фиолетовый `#a97cf0`, зелёный `#4ae08e`, «опасный» красный `#c2504a` |
| Панели | полупрозрачный тёмный камень `rgba(10,13,12,.86)` + фаска (светлая грань сверху-слева, тёмная снизу-справа) — сквозь них видно размытый мир |
| Ячейки инвентаря | 126×118, иконка режима 30×30 (`mode-*.png`), название, логин, подпись режима; цвет подписи кодирует режим, у выбранной ячейки — бирюзовая рамка и свечение |
| Диалоги | общий стиль `.dialog-pane`: каменные кнопки, «опасное» действие (удаление) — красная кнопка, иконка сундука в шапке |
| Логотип | оригинальная пиксель-графика `icon-enderchest.png` / `icon-enderchest-small.png` (свой рисунок, без ассетов игры) |

Все изображения — собственные, шрифт `Minecraft Rus` предоставлен автором проекта, иконки режимов
(`mode-plain/base64/md5/feistel/pbkdf2/aes.png`) нарисованы процедурно в стиле пиксель-арт.

### 7.2. Скриншоты (16 шт., сняты на финальной сборке)

| Файл | Что показано |
|---|---|
| [01-login.png](docs/screenshots/01-login.png) | окно входа: логотип, пиксельные подписи, каменные поля |
| [02-register.png](docs/screenshots/02-register.png) | регистрация, индикатор стойкости «Стойкий» |
| [03-main.png](docs/screenshots/03-main.png) | хранилище: инвентарь 7 записей, поиск, фильтр, детали |
| [04-main-revealed.png](docs/screenshots/04-main-revealed.png) | показ пароля и кнопка «Скрыть» |
| [05-entry-new.png](docs/screenshots/05-entry-new.png) | добавление записи (форма) |
| [06-entry-edit.png](docs/screenshots/06-entry-edit.png) | редактирование записи (та же форма) |
| [07-settings.png](docs/screenshots/07-settings.png) | настройки защиты и смена мастер-пароля |
| [08-confirm-logout.png](docs/screenshots/08-confirm-logout.png) | диалог подтверждения выхода |
| [09-confirm-delete.png](docs/screenshots/09-confirm-delete.png) | подтверждение удаления (красная кнопка) |
| [10-empty-vault.png](docs/screenshots/10-empty-vault.png) | пустое хранилище нового пользователя |
| [11-toast.png](docs/screenshots/11-toast.png) | всплывающее уведомление о копировании |
| [12-login-error.png](docs/screenshots/12-login-error.png) | сообщение об ошибке входа |
| [13-search-filter.png](docs/screenshots/13-search-filter.png) | поиск «alice» + фильтр «AES-256-GCM»: «Найдено 2 из 7» |
| [14-details-irreversible.png](docs/screenshots/14-details-irreversible.png) | необратимый режим MD5: только «Проверить» |
| [15-verify-prompt.png](docs/screenshots/15-verify-prompt.png) | диалог проверки пароля |
| [16-change-master-password.png](docs/screenshots/16-change-master-password.png) | смена мастер-пароля: три поля заполнены перед подтверждением |

### 7.3. Ручной сквозной прогон собранного JAR

Выполнен на `build/libs/EnderChest-1.0.1.jar` с базой `build/demo/securevault.db`
(сборка 1.0.1; в 1.0.2 изменены только запуск, упаковка и документация — интерфейс,
криптография и схема БД те же):

1. запуск из каталога `%TEMP%` — манифест `Class-Path` подхватил зависимости, открылось окно входа;
2. вход `alice` / `Vault!Master1` — хранилище с инвентарём из 7 записей, первая выбрана автоматически,
   в панели деталей видны логин, адрес, даты и комментарий;
3. регистрация нового пользователя `demo_user` / `Chest!Demo2025` — индикатор стойкости «Стойкий»,
   сразу открылось пустое хранилище с подсказкой «Сундук пуст. Нажмите «Добавить»…»;
4. формы добавления и редактирования: у новой записи пустые поля, у существующей (GitHub) — заполненные,
   подсказка «Оставьте поле пустым, чтобы сохранить текущий пароль»;
5. поиск «alice» — «Найдено 6 из 7», поиск + фильтр «AES-256-GCM» — «Найдено 2 из 7»;
   при пустом результате выводится «Ничего не найдено. Измените запрос или режим хранения»;
6. показ/скрытие пароля для AES-записи, копирование с тостом «Буфер обмена очистится через 30 с»,
   для MD5 — только «Проверить» и диалог ввода пароля;
7. подтверждения удаления и выхода — диалоги в стиле Minecraft, у удаления красная кнопка;
8. настройки защиты: PBKDF2/AES/Фейстель, путь к БД, смена мастер-пароля — пароль менялся на
   `Creeper!2025`, все 7 записей перешифровались, потребовался повторный вход, после входа
   секреты расшифровались, затем пароль возвращён на `Vault!Master1`;
9. горячие клавиши `Ctrl+F`, `Ctrl+N`, `Ctrl+E`, `Ctrl+D`, `Ctrl+L` и стрелки в инвентаре — работают;
10. дерево интерфейса проверено через UI Automation: кнопки и поля доступны, `fx:id`
    и обработчики сохранены.

Итог (сборка 1.0.1): `gradlew.bat clean build` — **BUILD SUCCESSFUL**, 144 теста зелёные,
`build/libs/EnderChest-1.0.1.jar` (490 КБ) запускается и работает.

---
## 8. Тестирование

```
gradlew.bat test
```

158 тестов, 0 падений, 0 пропусков (≈18 с суммарно по отчётам JUnit). Отчёт:
`build/reports/tests/test/index.html`.

| Тестовый класс | Тестов | Что проверяется |
|---|---:|---|
| `crypto.CryptoServiceTest` | 14 | все шесть режимов сквозь фасад, домены соли, ошибки |
| `crypto.AesGcmCryptoTest` | 10 | round-trip, случайный nonce, подмена AAD/шифротекста |
| `crypto.FeistelCipherTest` | 9 | обратимость, CBC, PKCS#7, граничные длины |
| `crypto.PasswordHasherTest` | 8 | PBKDF2: детерминизм, разные соли/итерации |
| `crypto.Md5HasherTest` | 7 | соль, регистр, отсутствие «голого» MD5 |
| `crypto.Base64EncoderTest` | 6 | кодирование/декодирование, пустые данные |
| `service.VaultServiceTest` | 18 | CRUD, поиск, фильтр, reveal/verify, права доступа |
| `service.AuthServiceTest` | 14 | регистрация, вход, дубликаты, смена мастер-пароля |
| `service.ValidationServiceTest` | 15 | границы полей, нормализация, стойкость пароля |
| `repository.VaultRepositoryTest` | 11 | SQL, изоляция пользователей, каскадное удаление |
| `repository.UserRepositoryTest` | 7 | уникальность логина, обновление учётных данных |
| `database.DatabaseMigratorTest` | 5 | миграция v1, идемпотентность, индексы |
| `config.AppConfigTest` | 8 | чтение properties, значения по умолчанию, валидация |
| `config.LoggingConfigTest` | 2 | конфигурация Log4j2, запись в файл |
| `model.StorageModeTest` | 9 | коды, обратимость, названия, `fromCode` |
| `integration.SecureVaultFlowTest` | 1 | сквозной сценарий: регистрация → CRUD → смена пароля |
| `launcher.PlatformResolverTest` | 14 | выбор каталога JavaFX (Windows, Linux, macOS x64 и arm64), неподдерживаемые ОС и архитектуры, сборка команды дочерней JVM, разделитель class-path, пути с пробелами и кириллицей, минимальная версия Java, режим «JavaFX уже в class-path» |

Все тесты работают на временных базах (`@TempDir`), мастер-пароль в тестах использует
сниженное число итераций PBKDF2 для скорости.

---

## 9. Документация

* **JavaDoc HTML:** `build/docs/javadoc/index.html` — документация всех пакетов,
  **включая приватные методы** (javadoc запускается с `-private` и проверкой разметки
  `-Xdoclint:all,-missing`). JavaDoc есть у каждого метода и конструктора: это проверяет
  `tools/Audit.java` — `WITHOUT JAVADOC: 0`, `BODY LONGER THAN 30 LINES: 0`.
  Собирается `gradlew.bat javadocHtml`. Штатная задача `javadoc` делегирует этой задаче:
  на путях с кириллицей Gradle/javadoc не могут прочитать свой argfile (см. раздел 11).
* **Заметки о переоформлении интерфейса:** [docs/UI-REDESIGN-NOTES.md](docs/UI-REDESIGN-NOTES.md) — что изменено, что намеренно оставлено, результаты проверки.
* **UML-диаграммы** (docs/diagrams, исходники .puml, рендер — PlantUML + Graphviz):
  * [диаграмма классов](docs/diagrams/EnderChest-class-diagram.png)
  * [диаграмма компонентов (слои)](docs/diagrams/EnderChest-architecture.png)
  * [диаграмма вариантов использования](docs/diagrams/EnderChest-use-case.png)
  * [диаграмма последовательности: вход](docs/diagrams/EnderChest-login-sequence.png)
  * [диаграмма деятельности: сохранение записи](docs/diagrams/EnderChest-save-entry.png)

---

## 10. Структура проекта

```
cursach/
├── build.gradle                  скрипт сборки (Java 21, JavaFX, JAR, dist, zip/tar.gz, javadocHtml)
├── settings.gradle               имя проекта: EnderChest (JAR — EnderChest-1.0.2.jar)
├── gradle.properties             параметры JVM демона Gradle
├── gradlew, gradlew.bat, gradle/ wrapper
├── .gitignore                   build/, .gradle/, *.db и прочие локальные файлы
├── docs/
│   ├── diagrams/                 UML: *.puml + *.png (5 диаграмм)
│   └── screenshots/              16 скриншотов интерфейса
├── tools/Audit.java             проверка «JavaDoc у каждого метода, тело ≤ 30 строк»
└── src/
    ├── main/java/ru/securevault/
    │   ├── Main.java               лаунчер: выбирает каталог JavaFX и запускает дочернюю JVM
    │   ├── AppMain.java            точка входа JavaFX (Application.launch)
    │   ├── SecureVaultApp.java
    │   ├── config/               AppConfig, LoggingConfig
    │   ├── controller/           AppContext, Login/Register/Main/EntryForm/Settings
    │   ├── crypto/               CryptoService, PasswordHasher, KeyDerivation,
    │   │                         AesGcmCrypto, FeistelCipher, Md5Hasher,
    │   │                         Base64Encoder, ProtectedValue
    │   ├── database/             DatabaseManager, DatabaseMigrator, TransactionWork
    │   ├── exception/            SecureVaultException + 7 наследников
    │   ├── launcher/             LaunchMode, PlatformResolver (правила запуска)
    │   ├── model/                User, VaultEntry, VaultEntryDraft, StorageMode
    │   ├── repository/           UserRepository, VaultRepository
    │   ├── service/              AuthService, VaultService, ValidationService, Session
    │   └── util/                 ViewLoader, Dialogs, ClipboardUtil, TimeFormats
    ├── main/resources/
    │   ├── config/application.properties
    │   └── ru/securevault/view/  login.fxml, register.fxml, main.fxml, css/app.css,
    │                             entry-form.fxml, settings.fxml, css/app.css
    └── test/java/ru/securevault/ 17 тестовых классов + support/TestEnvironment
```


---

## 11. Модель безопасности и ограничения

### 11.1. Что защищено

Файл базы SQLite (`~/.securevault/securevault.db`) **не шифруется целиком** — это
обычный файл, который можно скопировать. Защита работает на уровне полей и зависит от
выбранного режима хранения записи:

* в режимах **AES-256-GCM** и **шифр Фейстеля** пароль хранится зашифрованным; ключ
  выводится из мастер-пароля через PBKDF2 (210 000 итераций, соль на пользователя) и
  существует только в памяти во время сессии — на диске ключей нет;
* целостность шифротекста AES-GCM проверяется тегом аутентификации, AAD привязывает
  запись к её `uid`, поэтому подмена полей обнаруживается;
* мастер-пароль в базе не хранится: только PBKDF2-хеш и соль.

### 11.2. Что не защищено по замыслу

1. **Режим «Открытый вид» (PLAIN)** хранит пароль открытым текстом — так задумано в
   задании, интерфейс явно предупреждает об этом.
2. **Base64** — кодирование, а не шифрование: значение восстанавливается без пароля.
3. **MD5** — устаревший необратимый хеш: пароль не читается, но стойкость низкая,
   поэтому для MD5 доступна только проверка пароля, без показа.
4. **PBKDF2-режим** тоже необратим: пароль проверяется, но не восстанавливается.
5. Пока приложение открыто, мастер-пароль и производные ключи находятся в памяти JVM;
   защиты от вредоносного кода в том же процессе нет.
6. **Проект учебный**: он демонстрирует механизмы защиты, но не рассчитан на хранение
   реальных секретов.

### 11.3. Ограничения реализации

1. **Локальное хранение без синхронизации.** Одна база SQLite на пользователя ОС;
   многопользовательского режима и сетевого доступа нет (по заданию).
2. **Мастер-пароль нельзя восстановить.** Хранится только PBKDF2-хеш; при утрате пароля
   записи в режимах AES-256-GCM и Фейстеля восстановить невозможно.
3. **PBKDF2 210 000 итераций** даёт заметную задержку входа (~0,2–0,5 с) — это плата за
   стойкость; число итераций настраивается в `application.properties`.
4. **Путь проекта с кириллицей.** Windows + JDK 21: Gradle пишет argfile в системной
   кодировке, а javadoc читает его как UTF-8. Поэтому `gradle.properties` задаёт
   `-Dfile.encoding=windows-1251` для демона (иначе падают тесты), а JavaDoc собирается
   задачей `javadocHtml`, которая вызывает `javadoc` с относительными путями и без argfile.
   На пути без кириллицы ограничение не проявляется.
5. **JavaFX запускается в дочерней JVM.** JAR содержит только общие библиотеки в
   `Class-Path`, а JavaFX подключается модулями из `lib-<платформа>`: так на каждой
   системе загружается её собственный native-код и не возникает предупреждения
   `classes were loaded from unnamed module`. Побочные эффекты: лаунчер запускает второй
   процесс `java` (в диспетчере задач видно два процесса), а при убийстве лаунчера
   дочерний процесс завершается через shutdown hook.
6. **JavaFX-окна не тестируются автотестами** (нет TestFX в задании): покрытие
   бизнес-логики и БД — JUnit, интерфейс проверен ручным сквозным прогоном
   (вход, регистрация, CRUD через сервисы, поиск, показ пароля, настройки, выход).
7. **Шифр Фейстеля — учебный**, 64-битный блок и 16 раундов не соответствуют промышленным
   стандартам и приведены для демонстрации принципа построения блочных шифров.
8. **Буфер обмена** очищается через 30 с, но ОС может сохранять историю буфера —
   приложение не может этому воспрепятствовать.
9. **Доменные строки криптографии сохранили историческое имя.** Константы
   `SecureVault-KEK-v1`, `SecureVault-Feistel-Key-v1` и `SecureVault|v1|AES_GCM|uid=…`
   участвуют в выводе ключей и в AAD, поэтому при ребрендинге они намеренно оставлены
   без изменений: иначе перестали бы расшифровываться уже сохранённые записи. В
   настройках защиты эти значения показываются как есть — это не недоделка, а
   совместимость формата данных. Пакеты `ru.securevault.*`, имена классов и файл базы
   `securevault.db` по той же причине тоже не переименовывались.
10. **Wayland.** JavaFX 21 работает через X11, поэтому на Hyprland, Sway, GNOME Wayland и
    KDE Plasma Wayland нужен XWayland (`xorg-xwayland`) и заданная переменная `DISPLAY`.
    Каталог `~/.openjfx/cache`, куда JavaFX распаковывает нативные библиотеки, должен быть
    доступен на запись: в песочницах с read-only `HOME` приложение не стартует.
11. **Требуется Java 21 или новее.** Лаунчер и сценарии запуска проверяют версию и
    завершаются с кодом 1 и понятным сообщением, если она ниже.

---

## 12. Сторонние материалы

* **Шрифт Minecraft Rus** — сторонний материал, предоставлен автором проекта; права
  принадлежат правообладателям, используется исключительно в учебных целях.
* Приложение **не связано** с Mojang Studios и Microsoft. «Minecraft» — товарный знак
  Mojang AB; упоминание носит описательный характер и не подразумевает одобрения.
* **Библиотеки:** JavaFX 21 (GPL v2 + Classpath Exception), Xerial SQLite JDBC
  (Apache-2.0), Apache Log4j2 (Apache-2.0), JUnit 5 (EPL-2.0).
* **Лицензия на исходный код** проекта — MIT, см. [LICENSE](LICENSE).
