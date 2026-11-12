package ru.medanalytics.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static ApiException notFound(String entity) {
        return new ApiException(
                HttpStatus.NOT_FOUND, entity + " не найден"
        );
    }

    public static ApiException conflict(String message) {
        return new ApiException(HttpStatus.CONFLICT, message);
    }

    public static ApiException forbidden() {
        return new ApiException(
                HttpStatus.FORBIDDEN, "Недостаточно прав"
        );
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    public static void checkVersion(long actual, Long expected) {
        if (expected == null || actual != expected) {
            throw conflict("Объект уже изменен. Обновите данные.");
        }
    }
}