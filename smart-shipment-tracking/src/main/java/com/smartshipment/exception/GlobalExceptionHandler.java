package com.smartshipment.exception;

import java.net.URI;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.HandlerMapping;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new TreeMap<>();
        for (var error : exception.getBindingResult().getAllErrors()) {
            String field = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            errors.putIfAbsent(field, message(error.getDefaultMessage()));
        }
        return validation(errors, headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception.isForReturnValue()) {
            return handleExceptionInternal(exception, null, headers, status, request);
        }
        Map<String, String> errors = new TreeMap<>();
        for (var result : exception.getParameterValidationResults()) {
            if (result instanceof ParameterErrors beanErrors) {
                for (var error : beanErrors.getFieldErrors()) {
                    errors.putIfAbsent(error.getField(), message(error.getDefaultMessage()));
                }
            } else {
                var parameter = result.getMethodParameter();
                String name = parameter.getParameterName();
                if (name == null) {
                    name = "arg" + parameter.getParameterIndex();
                }
                for (var error : result.getResolvableErrors()) {
                    errors.putIfAbsent(name, message(error.getDefaultMessage()));
                }
            }
        }
        return validation(errors, headers, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> constraintViolation(ConstraintViolationException exception, WebRequest request) {
        Map<String, String> errors = new TreeMap<>();
        for (var violation : exception.getConstraintViolations()) {
            String path = violation.getPropertyPath().toString();
            String field = path.substring(path.lastIndexOf('.') + 1);
            errors.putIfAbsent(field, violation.getMessage());
        }
        return validation(errors, new HttpHeaders(), request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return error(HttpStatus.BAD_REQUEST, "Request body is missing or contains invalid JSON.", headers, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String field = exception instanceof MethodArgumentTypeMismatchException argument
                ? argument.getName() : "parameter";
        return validation(Map.of(field, "Invalid value."), headers, request);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Object> entityNotFound(EntityNotFoundException exception, WebRequest request) {
        return error(HttpStatus.NOT_FOUND, "Requested record was not found.", new HttpHeaders(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> dataConflict(DataIntegrityViolationException exception, WebRequest request) {
        return error(HttpStatus.CONFLICT, "The operation conflicts with existing data.", new HttpHeaders(), request);
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<Object> staleVersion(Exception exception, WebRequest request) {
        return error(HttpStatus.CONFLICT, "The record was modified. Reload it before trying again.", new HttpHeaders(), request);
    }

    @ExceptionHandler({
            PessimisticLockingFailureException.class,
            PessimisticLockException.class,
            LockTimeoutException.class
    })
    public ResponseEntity<Object> lockedRecord(Exception exception, WebRequest request) {
        log.warn("Database lock failed: endpoint={}, cause={}", endpoint(request), exception.getClass().getSimpleName());
        return error(HttpStatus.CONFLICT, "Another operation is updating this record. Reload it before trying again.", new HttpHeaders(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> unexpectedError(Exception exception, WebRequest request) {
        logFailure(exception, request);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.", new HttpHeaders(), request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            logFailure(exception, request);
            body = ProblemDetail.forStatusAndDetail(status, "An unexpected error occurred.");
        }
        return super.handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail detail ? detail : ProblemDetail.forStatus(status);
        if (request instanceof ServletWebRequest servletRequest) {
            problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, responseHeaders, status);
    }

    private ResponseEntity<Object> validation(Map<String, String> errors, HttpHeaders headers, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
        problem.setProperty("errors", errors);
        return createResponseEntity(problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    private ResponseEntity<Object> error(HttpStatus status, String detail, HttpHeaders headers, WebRequest request) {
        return createResponseEntity(ProblemDetail.forStatusAndDetail(status, detail), headers, status, request);
    }

    private void logFailure(Exception exception, WebRequest request) {
        log.error("Request failed: endpoint={}", endpoint(request), exception);
    }

    private String endpoint(WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest) {
            var httpRequest = servletRequest.getRequest();
            Object route = httpRequest.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
            return httpRequest.getMethod() + " " + (route == null ? "<unmapped>" : route);
        }
        return "<unknown>";
    }

    private String message(String message) {
        return message == null ? "Invalid value." : message;
    }
}
