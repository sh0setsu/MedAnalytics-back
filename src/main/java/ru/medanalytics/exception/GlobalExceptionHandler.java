package ru.medanalytics.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.log4j.Log4j2;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.method.MethodValidationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ru.medanalytics.dto.Api;

import java.time.Instant;
import java.util.*;

@RestControllerAdvice
@Log4j2
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Api.ErrorResponse> business(
            ApiException ex, HttpServletRequest request
    ) {
        log.warn("Business request rejected: status={}", ex.getStatus().value());
        return response(ex.getStatus(), ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Api.ErrorResponse> validation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> fields = new LinkedHashMap<>();

        ex.getBindingResult().getFieldErrors().forEach(
                e -> fields.putIfAbsent(e.getField(), e.getDefaultMessage())
        );

        return response(
                HttpStatus.BAD_REQUEST,
                "Некорректные данные",
                request,
                fields
        );
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            ConstraintViolationException.class,
            HandlerMethodValidationException.class,
            MethodValidationException.class
    })
    ResponseEntity<Api.ErrorResponse> malformed(
            Exception ex, HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST,
                "Некорректный запрос",
                request,
                Map.of()
        );
    }

    @ExceptionHandler({
            DataIntegrityViolationException.class,
            ObjectOptimisticLockingFailureException.class
    })
    ResponseEntity<Api.ErrorResponse> conflict(
            Exception ex, HttpServletRequest request
    ) {
        log.warn("Database conflict: type={}", ex.getClass().getSimpleName());
        return response(
                HttpStatus.CONFLICT,
                "Конфликт данных: запись уже существует или была изменена",
                request,
                Map.of()
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Api.ErrorResponse> denied(
            AccessDeniedException ex, HttpServletRequest request
    ) {
        return response(
                HttpStatus.FORBIDDEN,
                "Недостаточно прав",
                request,
                Map.of()
        );
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Api.ErrorResponse> unexpected(
            Exception ex, HttpServletRequest request
    ) {
        log.error("Unhandled request failure", ex);
        return response(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Внутренняя ошибка сервера",
                request,
                Map.of()
        );
    }

    @ExceptionHandler(ru.medanalytics.account.AccountService.InvalidToken.class)
    ResponseEntity<Api.ErrorResponse> invalidVerificationToken(
            HttpServletRequest request
    ) {
        String message = "Ссылка недействительна, уже использована или просрочена";
        return response(HttpStatus.BAD_REQUEST, message, request, Map.of("token", message));
    }

    @ExceptionHandler({
            org.springframework.web.multipart.MaxUploadSizeExceededException.class,
            org.springframework.web.multipart.support.MissingServletRequestPartException.class
    })
    ResponseEntity<Api.ErrorResponse> invalidAvatarUpload(HttpServletRequest request) {
        String message = "Передай файл изображения в поле file; максимальный размер — 2 МБ";
        return response(HttpStatus.BAD_REQUEST, message, request, Map.of("file", message));
    }

    @ExceptionHandler(ru.medanalytics.search.SearchService.InvalidFilter.class)
    ResponseEntity<Api.ErrorResponse> invalidSearch(
            ru.medanalytics.search.SearchService.InvalidFilter ex,
            HttpServletRequest request
    ) {
        return response(
                HttpStatus.BAD_REQUEST, "Некорректные параметры поиска", request,
                Map.of(ex.field(), ex.getMessage())
        );
    }

    private ResponseEntity<Api.ErrorResponse> response(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            Map<String, String> fields
    ) {
        return ResponseEntity.status(status).body(
                new Api.ErrorResponse(
                        Instant.now(), status.value(), status.name(),
                        message, request.getRequestURI(), fields
                )
        );
    }
}