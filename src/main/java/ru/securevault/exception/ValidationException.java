package ru.securevault.exception;

import java.util.List;

/**
 * Нарушение правил валидации пользовательского ввода.
 *
 * <p>Исключение хранит полный список нарушений, чтобы интерфейс мог показать
 * их одновременно, а не по одному.</p>
 */
public class ValidationException extends SecureVaultException {

    private static final long serialVersionUID = 1L;

    private final transient List<String> violations;

    /**
     * @param violations список нарушений (не пустой)
     */
    public ValidationException(List<String> violations) {
        super(String.join(" ", violations));
        this.violations = List.copyOf(violations);
    }

    /**
     * @param message единственное нарушение
     */
    public ValidationException(String message) {
        super(message);
        this.violations = List.of(message);
    }

    /**
     * @return неизменяемый список всех найденных нарушений
     */
    public List<String> getViolations() {
        return violations;
    }
}
