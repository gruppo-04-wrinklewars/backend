package com.wrinklewars.controllers;

import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Friendly API errors without exposing stack traces or SQL. */
@RestControllerAdvice
@Order(-1) // Run before Spring Boot's default problem-details advice (order 0).
public class ApiErrorHandler {
    /** Explicit RFC-compatible wire representation, including the default type URI. */
    @io.swagger.v3.oas.annotations.media.Schema(name="ApiProblem")
    public record ApiProblem(String type, String title, int status, String detail) {}

    /** Keep the HTTP status and problem body consistent across JSON converters. */
    private static ResponseEntity<ApiProblem> response(ProblemDetail detail) {
        return ResponseEntity.status(detail.getStatus())
            .contentType(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON)
            .body(new ApiProblem("about:blank", detail.getTitle(), detail.getStatus(), detail.getDetail()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiProblem> error(ResponseStatusException ex) {
        var detail = ProblemDetail.forStatusAndDetail(ex.getStatusCode(),
            ex.getReason() == null ? "Operazione non consentita" : ex.getReason());
        return response(detail);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class,MissingServletRequestParameterException.class,jakarta.validation.ConstraintViolationException.class})
    public ResponseEntity<ApiProblem> invalid(Exception ex) {
        return response(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Dati della richiesta non validi"));
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiProblem> integrity(DataIntegrityViolationException ex) {
        return response(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,"Operazione incompatibile con i vincoli dei dati"));
    }
    @ExceptionHandler({OptimisticLockingFailureException.class,PessimisticLockingFailureException.class})
    public ResponseEntity<ApiProblem> conflict(Exception ex) {
        return response(ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT, "Questa operazione è stata aggiornata da un'altra richiesta. Ricarica l'elenco e riprova."));
    }
    /** Unmapped HTTP resources have the same localized error contract. */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiProblem> missingResource(Exception ex) {
        return response(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,"Risorsa non trovata"));
    }
}
