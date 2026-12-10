# EnderChest — локальный менеджер паролей (курсовой проект)

> **Курсовая работа** по дисциплине «Разработка защищённых сетевых приложений»,
> СПбГУТ, кафедра защищённых систем связи (ЗСС). **Тема №9:** менеджер паролей.
> **Руководитель:** Цветков А. Ю. **Автор:** Алексеев И. А., группа ИБ-2514.

Учебный проект по дисциплине «Программирование на Java»: настольное приложение для
хранения паролей в локальной базе SQLite с наглядной демонстрацией шести способов
хранения секрета — от «в открытом виде» до AES-256-GCM.

| Параметр | Значение |
|---|---|
| Сборка | `gradlew.bat build` — **BUILD SUCCESSFUL** |
| Тесты | **144 теста, 16 тестовых классов, 0 падений, 0 пропусков** |
| Java | 21 LTS (Microsoft OpenJDK 21.0.13.1) |
| Запуск | `java -jar build/libs/EnderChest-1.0.0.jar` |
| Документация | `build/docs/javadoc/index.html` |
| UML | `docs/diagrams/*.png` (+ исходники `*.puml`) |
| Репозиторий | https://github.com/Seinydp/enderchest-password-manager |
| Готовая сборка | [Release v1.0.0 — EnderChest-1.0.0.zip](https://github.com/Seinydp/enderchest-password-manager/releases/tag/v1.0.0) |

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

### 3.1. Сборка

```bat
gradlew.bat clean build
```

Задача `build` выполняет: компиляцию, **144 теста**, сборку исполняемого JAR,
копирование runtime-зависимостей в `build/libs/lib`, **готовый дистрибутив
`build/dist/EnderChest` (+ zip)** и генерацию JavaDoc HTML.

Отдельные задачи:

```bat
gradlew.bat test                       :: только тесты
gradlew.bat javadocHtml                :: только JavaDoc HTML (build/docs/javadoc)
gradlew.bat dist                       :: только дистрибутив (build/dist/EnderChest + zip)
gradlew.bat dist -PallPlatforms=true   :: то же + JavaFX для Linux и macOS в lib-linux/ и т. д.
gradlew.bat run                        :: запуск из исходников (JavaFX-плагин)
```

### 3.2. Запуск собранного приложения

```bat
java -jar build\libs\EnderChest-1.0.0.jar
```

Манифест JAR содержит `Main-Class: ru.securevault.Main` и `Class-Path`, указывающий на
каталог `lib/` рядом с JAR, поэтому приложение запускается **из любого рабочего каталога**
(проверено запуском из `%TEMP%`):

```bat
cd %TEMP%
java -jar C:\путь\build\dist\EnderChest\EnderChest-1.0.0.jar
```

Каталог `lib/` (7 JAR) обязателен. Если JavaFX не найден, приложение не показывает
стектрейс, а печатает подсказку «запускайте из папки с lib/» и завершается с кодом 1.

База данных и журналы создаются автоматически:

* БД: `~/.securevault/securevault.db` (путь можно переопределить:
  `java "-Dsecurevault.database.path=D:\path\vault.db" -jar build\libs\EnderChest-1.0.0.jar`);
* журнал: `~/.securevault/logs/securevault.log`.

### 3.3. Готовый дистрибутив

`gradlew.bat dist` собирает папку, которую можно просто скопировать и запустить:

```
build/dist/EnderChest/
├── EnderChest-1.0.0.jar
├── lib/                7 JAR: JavaFX (windows), SQLite, Log4j2
├── EnderChest.bat      запуск для Windows
├── EnderChest.sh       запуск для Linux/macOS
└── README.txt
build/dist/EnderChest-1.0.0.zip   — тот же каталог архивом (24 МБ)
```

Готовый архив без сборки: [Release v1.0.0](https://github.com/Seinydp/enderchest-password-manager/releases/tag/v1.0.0) (`EnderChest-1.0.0.zip`, JavaFX для Windows).

Скрипты переходят в свой каталог, поэтому работают из любого места. Дополнительно
ключ `-PallPlatforms=true` кладёт JavaFX для `linux`, `mac` и `mac-aarch64` в отдельные
каталоги `lib-linux/`, `lib-mac/`, `lib-mac-aarch64/` (по умолчанию выключено, чтобы не
тащить 50 МБ и не подсунуть JVM чужой native-код).

### 3.4. Демонстрационные данные (необязательно)

В каталоге `build/demo` лежит база с пользователем **alice** и мастер-паролем
**`Vault!Master1`**, содержащая 7 записей во всех шести режимах:

```bat
java "-Dsecurevault.database.path=build\demo\securevault.db" -jar build\libs\EnderChest-1.0.0.jar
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

Выполнен на `build/libs/EnderChest-1.0.0.jar` с базой `build/demo/securevault.db`:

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

Итог: `gradlew.bat clean build` — **BUILD SUCCESSFUL**, 144 теста зелёные,
`build/libs/EnderChest-1.0.0.jar` (490 КБ) запускается и работает.

---
## 8. Тестирование

```
gradlew.bat test
```

144 теста, 0 падений, 0 пропусков (24 с). Отчёт:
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

Все тесты работают на временных базах (`@TempDir`), мастер-пароль в тестах использует
сниженное число итераций PBKDF2 для скорости.

---

## 9. Документация

* **JavaDoc HTML:** `build/docs/javadoc/index.html` (75 страниц, **включая приватные
  методы**: задача передаёт javadoc флаг `-private` и проверку разметки
  `-Xdoclint:all,-missing`; документация есть у всех 352 методов и конструкторов).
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
├── build.gradle                  скрипт сборки (Java 21, JavaFX, JAR, javadocHtml)
├── settings.gradle               имя проекта: EnderChest (JAR — EnderChest-1.0.0.jar)
├── gradle.properties             параметры JVM демона Gradle
├── gradlew, gradlew.bat, gradle/ wrapper
├── .gitignore                   build/, .gradle/, *.db и прочие локальные файлы
├── docs/
│   ├── diagrams/                 UML: *.puml + *.png (5 диаграмм)
│   └── screenshots/              16 скриншотов интерфейса
├── tools/Audit.java             проверка «JavaDoc у каждого метода, тело ≤ 30 строк»
└── src/
    ├── main/java/ru/securevault/
    │   ├── Main.java, SecureVaultApp.java
    │   ├── config/               AppConfig, LoggingConfig
    │   ├── controller/           AppContext, Login/Register/Main/EntryForm/Settings
    │   ├── crypto/               CryptoService, PasswordHasher, KeyDerivation,
    │   │                         AesGcmCrypto, FeistelCipher, Md5Hasher,
    │   │                         Base64Encoder, ProtectedValue
    │   ├── database/             DatabaseManager, DatabaseMigrator, TransactionWork
    │   ├── exception/            SecureVaultException + 7 наследников
    │   ├── model/                User, VaultEntry, VaultEntryDraft, StorageMode
    │   ├── repository/           UserRepository, VaultRepository
    │   ├── service/              AuthService, VaultService, ValidationService, Session
    │   └── util/                 ViewLoader, Dialogs, ClipboardUtil, TimeFormats
    ├── main/resources/
    │   ├── config/application.properties
    │   └── ru/securevault/view/  login.fxml, register.fxml, main.fxml, css/app.css,
    │                             entry-form.fxml, settings.fxml, css/app.css
    └── test/java/ru/securevault/ 16 тестовых классов + support/TestEnvironment
```

Артефакты сборки:

```
build/libs/EnderChest-1.0.0.jar     исполняемый JAR (около 0.5 МБ)
build/libs/lib/                     7 runtime-JAR (JavaFX, SQLite, Log4j2)
build/dist/EnderChest/              готовый дистрибутив: JAR, lib/, .bat, .sh, README.txt
build/dist/EnderChest-1.0.0.zip     тот же дистрибутив архивом
build/docs/javadoc/index.html       JavaDoc HTML (с приватными методами)
build/reports/tests/test/index.html отчёт JUnit 5
```

---

## 11. Ограничения и известные особенности

1. **Локальное хранение без синхронизации.** Одна база SQLite на пользователя ОС;
   многопользовательского режима и сетевого доступа нет (по заданию).
2. **Мастер-пароль нельзя восстановить.** Хранится только PBKDF2-хеш; при утрате пароля
   записи в режимах AES-256-GCM и Фейстеля восстановить невозможно.
3. **Режимы PLAIN/Base64/MD5/PBKDF2 не защищают секрет от чтения базы.** PLAIN и Base64
   обратимы без пароля, MD5/PBKDF2 необратимы (пароль только проверяется). Это
   осознанная часть учебного задания и явно показано в подсказках интерфейса.
4. **PBKDF2 210 000 итераций** даёт заметную задержку входа (~0,2–0,5 с) — это плата за
   стойкость; число итераций настраивается в `application.properties`.
5. **Путь проекта с кириллицей.** Windows + JDK 21: Gradle пишет argfile в системной
   кодировке, а javadoc читает его как UTF-8. Поэтому `gradle.properties` задаёт
   `-Dfile.encoding=windows-1251` для демона (иначе падают тесты), а JavaDoc собирается
   задачей `javadocHtml`, которая вызывает `javadoc` с относительными путями и без argfile.
   На пути без кириллицы ограничение не проявляется.
6. **JAR немодульный.** JavaFX подключён через classpath, поэтому при запуске выводится
   предупреждение `Unsupported JavaFX configuration: classes were loaded from unnamed
   module`. На работу не влияет; модульный вариант потребовал бы `jlink`/`jpackage`.
7. **JavaFX-окна не тестируются автотестами** (нет TestFX в задании): покрытие
   бизнес-логики и БД — JUnit, интерфейс проверен ручным сквозным прогоном
   (вход, регистрация, CRUD через сервисы, поиск, показ пароля, настройки, выход).
8. **Шифр Фейстеля — учебный**, 64-битный блок и 16 раундов не соответствуют промышленным
   стандартам и приведены для демонстрации принципа построения блочных шифров.
9. **Буфер обмена** очищается через 30 с, но ОС может сохранять историю буфера —
   приложение не может этому воспрепятствовать.
10. **Доменные строки криптографии сохранили историческое имя.** Константы
    `SecureVault-KEK-v1`, `SecureVault-Feistel-Key-v1` и `SecureVault|v1|AES_GCM|uid=…`
    участвуют в выводе ключей и в AAD, поэтому при ребрендинге они намеренно оставлены
    без изменений: иначе перестали бы расшифровываться уже сохранённые записи. В
    настройках защиты эти значения показываются как есть — это не недоделка, а
    совместимость формата данных. Пакеты `ru.securevault.*`, имена классов и файл базы
    `securevault.db` по той же причине тоже не переименовывались.

---

## 12. Соответствие требованиям задания

| Требование | Где реализовано |
|---|---|
| Java 21, Gradle, JavaFX, SQLite/JDBC, Log4j2, JUnit 5, JCA, Stream API, JavaDoc | `build.gradle`, `src/main/java`, `src/main/resources` |
| Пакеты `model, repository, service, crypto, database, controller, config, exception, util` | `src/main/java/ru/securevault/*` |
| Классы `Main`, `DatabaseManager`, `User`, `VaultEntry`, `UserRepository`, `VaultRepository`, `AuthService`, `VaultService`, `CryptoService`, `PasswordHasher`, `AesGcmCrypto`, `FeistelCipher`, `Base64Encoder`, `Md5Hasher`, `ValidationService`, `LoggingConfig` | все присутствуют (см. дерево проекта) |
| 6 режимов хранения | `StorageMode`, `CryptoService` |
| Окна: вход, регистрация, хранилище, добавление, редактирование, настройки | `*.fxml` + контроллеры |
| Поиск, фильтр, показ пароля, копирование, уведомления, ошибки, подтверждение удаления, выход | `MainController`, `Dialogs`, `ClipboardUtil` |
| Бизнес-логика вне контроллеров | контроллеры вызывают только `service`/`util` |
| Интерфейс в эстетике Minecraft Java Edition 1.14.4 (пиксель-шрифт, каменные кнопки, инвентарь, размытый фон) | `view/css/app.css`, `view/img/*`, `view/fonts/*`, все `*.fxml` |
| Единая визуальная система всех окон и диалогов | классы CSS `.app-root`, `.auth-root`, `.dialog-root`, `.card`, `.slot`, `.dialog-pane`, общий `Dialogs.style()` |

---

## 13. Сторонние материалы

* **Шрифт Minecraft Rus** — сторонний материал, предоставлен автором проекта; права
  принадлежат правообладателям, используется исключительно в учебных целях.
* Приложение **не связано** с Mojang Studios и Microsoft. «Minecraft» — товарный знак
  Mojang AB; упоминание носит описательный характер и не подразумевает одобрения.
* **Библиотеки:** JavaFX 21 (GPL v2 + Classpath Exception), Xerial SQLite JDBC
  (Apache-2.0), Apache Log4j2 (Apache-2.0), JUnit 5 (EPL-2.0).
* **Лицензия на исходный код** проекта — MIT, см. [LICENSE](LICENSE).