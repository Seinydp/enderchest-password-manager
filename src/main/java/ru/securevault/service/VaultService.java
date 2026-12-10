package ru.securevault.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import ru.securevault.crypto.CryptoService;
import ru.securevault.crypto.ProtectedValue;
import ru.securevault.exception.AuthenticationException;
import ru.securevault.exception.EntityNotFoundException;
import ru.securevault.exception.ValidationException;
import ru.securevault.model.StorageMode;
import ru.securevault.model.VaultEntry;
import ru.securevault.model.VaultEntryDraft;
import ru.securevault.repository.VaultRepository;

/**
 * Бизнес-логика хранилища паролей.
 *
 * <p>Сервис привязан к активной сессии: все операции автоматически
 * ограничены идентификатором текущего пользователя, поэтому получить или
 * изменить чужую запись через него невозможно. Поиск и фильтрация выполняются
 * потоковым API над списком записей пользователя.</p>
 */
public final class VaultService {

    private static final Logger LOG = LogManager.getLogger(VaultService.class);

    private final Session session;
    private final VaultRepository repository;
    private final CryptoService cryptoService;
    private final ValidationService validationService;

    /**
     * @param session           активная сессия пользователя
     * @param repository        доступ к записям хранилища
     * @param cryptoService     криптографические операции
     * @param validationService проверка ввода
     */
    public VaultService(Session session,
                        VaultRepository repository,
                        CryptoService cryptoService,
                        ValidationService validationService) {
        this.session = Objects.requireNonNull(session, "session не должен быть null");
        this.repository = Objects.requireNonNull(repository, "repository не должен быть null");
        this.cryptoService = Objects.requireNonNull(cryptoService, "cryptoService не должен быть null");
        this.validationService = Objects.requireNonNull(validationService, "validationService не должен быть null");
    }

    /**
     * @return все записи текущего пользователя
     */
    public List<VaultEntry> findAll() {
        requireActiveSession();
        return repository.findAllByUserId(session.getUserId());
    }

    /**
     * Ищет записи по подстроке и фильтрует по режиму хранения.
     *
     * <p>Поиск выполняется без учёта регистра по названию сервиса, логину,
     * адресу сайта и комментарию. Результат упорядочен по названию сервиса.</p>
     *
     * @param query текст запроса; пустая строка или {@code null} — без фильтра
     * @param mode  режим хранения; {@code null} — все режимы
     * @return отфильтрованный список
     */
    public List<VaultEntry> search(String query, StorageMode mode) {
        requireActiveSession();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return repository.findAllByUserId(session.getUserId()).stream()
                .filter(entry -> mode == null || entry.getStorageMode() == mode)
                .filter(entry -> needle.isEmpty() || matches(entry, needle))
                .sorted(Comparator.comparing(VaultEntry::getServiceName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(VaultEntry::getLogin, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /**
     * Создаёт запись, защищая пароль выбранным способом.
     *
     * @param draft данные формы
     * @return сохранённая запись
     * @throws ValidationException если данные не соответствуют правилам
     */
    public VaultEntry create(VaultEntryDraft draft) {
        requireActiveSession();
        validationService.validateEntry(draft, true);
        long userId = session.getUserId();
        String serviceName = draft.serviceName().trim();
        String login = draft.login().trim();
        StorageMode mode = draft.storageMode();
        ProtectedValue protectedValue = cryptoService.protect(draft.password(), mode,
                session.getMasterKey(), userId);
        Instant now = Instant.now();
        VaultEntry entry = new VaultEntry(0L, userId, serviceName, login, protectedValue.data(),
                ValidationService.normalizeUrl(draft.websiteUrl()),
                ValidationService.normalizeNotes(draft.notes()),
                mode, protectedValue.salt(), protectedValue.nonce(), now, now);
        VaultEntry saved = repository.save(entry);
        LOG.info("Создана запись id={} в режиме {}", saved.getId(), mode.getCode());
        return saved;
    }

    /**
     * Редактирует запись текущего пользователя.
     *
     * <p>Если пароль не введён, прежнее защищённое значение сохраняется.
     * Сменить режим хранения можно только вместе с новым паролем — иначе
     * необратимый хеш нельзя было бы преобразовать в шифротекст.</p>
     *
     * @param entryId идентификатор записи
     * @param draft   новые данные
     * @return обновлённая запись
     * @throws EntityNotFoundException если запись не найдена или принадлежит другому пользователю
     * @throws ValidationException     если данные некорректны
     */
    public VaultEntry update(long entryId, VaultEntryDraft draft) {
        requireActiveSession();
        VaultEntry existing = requireOwned(entryId);
        validationService.validateEntry(draft, false);
        StorageMode mode = draft.storageMode();
        if (mode != existing.getStorageMode() && !draft.hasPassword()) {
            throw new ValidationException("Чтобы изменить режим хранения, введите пароль заново.");
        }

        VaultEntry updated = existing.withDetails(draft.serviceName().trim(), draft.login().trim(),
                ValidationService.normalizeUrl(draft.websiteUrl()),
                ValidationService.normalizeNotes(draft.notes()));
        if (draft.hasPassword()) {
            ProtectedValue protectedValue = cryptoService.protect(draft.password(), mode,
                    session.getMasterKey(), session.getUserId());
            updated = updated.withProtectedData(mode, protectedValue.data(),
                    protectedValue.salt(), protectedValue.nonce());
        }
        updated = updated.withUpdatedAt(Instant.now());
        if (!repository.update(updated)) {
            throw new EntityNotFoundException("Запись не найдена.");
        }
        LOG.info("Изменена запись id={} (режим {})", entryId, updated.getStorageMode().getCode());
        return updated;
    }

    /**
     * Удаляет запись текущего пользователя.
     *
     * @param entryId идентификатор записи
     * @throws EntityNotFoundException если запись не найдена или принадлежит другому пользователю
     */
    public void delete(long entryId) {
        requireActiveSession();
        if (!repository.deleteById(entryId, session.getUserId())) {
            throw new EntityNotFoundException("Запись не найдена.");
        }
        LOG.info("Удалена запись id={}", entryId);
    }

    /**
     * Восстанавливает пароль записи, если режим обратим.
     *
     * @param entryId идентификатор записи
     * @return открытый пароль либо пустой {@link Optional} для MD5/PBKDF2
     * @throws EntityNotFoundException если запись не найдена
     */
    public Optional<String> revealPassword(long entryId) {
        requireActiveSession();
        VaultEntry entry = requireOwned(entryId);
        Optional<String> secret = cryptoService.reveal(toProtectedValue(entry), entry.getStorageMode(),
                session.getMasterKey(), session.getUserId());
        if (secret.isEmpty()) {
            LOG.info("Показ пароля невозможен: необратимый режим {}", entry.getStorageMode().getCode());
        }
        return secret;
    }

    /**
     * Проверяет введённый пароль по сохранённому значению (в том числе для хешей).
     *
     * @param entryId   идентификатор записи
     * @param candidate проверяемый пароль
     * @return {@code true}, если пароль совпадает
     * @throws EntityNotFoundException если запись не найдена
     */
    public boolean verifyPassword(long entryId, String candidate) {
        requireActiveSession();
        VaultEntry entry = requireOwned(entryId);
        boolean matches = cryptoService.verifySecret(candidate, toProtectedValue(entry),
                entry.getStorageMode(), session.getMasterKey(), session.getUserId());
        LOG.info("Проверка пароля записи id={}: {}", entryId, matches ? "совпадает" : "не совпадает");
        return matches;
    }

    /**
     * @return количество записей текущего пользователя
     */
    public long count() {
        requireActiveSession();
        return repository.countByUserId(session.getUserId());
    }

    /**
     * Загружает запись и проверяет, что она принадлежит текущему пользователю.
     *
     * <p>Проверка выполняется дважды: в SQL-запросе и в коде. Так доступ к чужой
     * записи исключён даже при ошибке в запросе.</p>
     *
     * @param entryId идентификатор записи
     * @return запись текущего пользователя
     * @throws EntityNotFoundException если запись не найдена или чужая
     */

    private VaultEntry requireOwned(long entryId) {
        VaultEntry entry = repository.findById(entryId, session.getUserId())
                .orElseThrow(() -> new EntityNotFoundException("Запись не найдена."));
        if (entry.getUserId() != session.getUserId()) {
            LOG.warn("Отклонён доступ к записи id={} другого пользователя", entryId);
            throw new EntityNotFoundException("Запись не найдена.");
        }
        return entry;
    }

    /**
     * Проверяет, что сессия ещё активна.
     *
     * @throws AuthenticationException если сессия завершена (например, после смены пароля)
     */

    private void requireActiveSession() {
        if (!session.isActive()) {
            throw new AuthenticationException("Сессия завершена. Войдите в аккаунт заново.");
        }
    }

    /**
     * Проверяет, содержит ли запись искомую подстроку хотя бы в одном поле.
     *
     * @param entry  проверяемая запись
     * @param needle запрос в нижнем регистре
     * @return {@code true}, если совпадение найдено
     */

    private static boolean matches(VaultEntry entry, String needle) {
        return Stream.of(entry.getServiceName(), entry.getLogin(), entry.getWebsiteUrl(), entry.getNotes())
                .filter(Objects::nonNull)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .anyMatch(value -> value.contains(needle));
    }

    /**
     * Оборачивает защищённые поля записи в значение для криптосервиса.
     *
     * @param entry запись хранилища
     * @return данные, соль и nonce в виде {@link ProtectedValue}
     */
    private static ProtectedValue toProtectedValue(VaultEntry entry) {
        return new ProtectedValue(entry.getPasswordData(), entry.getSalt(), entry.getNonce());
    }
}
