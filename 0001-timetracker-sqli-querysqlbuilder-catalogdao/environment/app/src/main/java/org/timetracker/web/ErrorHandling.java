package org.timetracker.web;

import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;

import java.util.List;
import java.util.Map;

/** Error handling: JSON for the API, error page for everything else. */
public final class ErrorHandling {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandling.class);

    private ErrorHandling() {
    }

    @RestControllerAdvice(assignableTypes = AnalysisApiController.class)
    public static class Api {

        @ExceptionHandler(ValidationException.class)
        public ResponseEntity<Map<String, Object>> validation(ValidationException e) {
            return ResponseEntity.badRequest().body(Map.of("errors", e.getErrors()));
        }

        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<Map<String, Object>> unreadable(HttpMessageNotReadableException e) {
            String msg = e.getCause() instanceof InvalidFormatException ife
                    ? "Invalid value '" + ife.getValue() + "'"
                    : "Malformed request";
            return ResponseEntity.badRequest().body(Map.of("errors", List.of(msg)));
        }

        @ExceptionHandler(NotFoundException.class)
        public ResponseEntity<Map<String, Object>> notFound(NotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("errors", List.of(e.getMessage())));
        }

        @ExceptionHandler(AccessDeniedException.class)
        public ResponseEntity<Map<String, Object>> denied(AccessDeniedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("errors", List.of(e.getMessage())));
        }
    }

    @ControllerAdvice(assignableTypes = {AnalysisController.class, TimeController.class, ImportController.class,
            AdminUserController.class, AdminCatalogController.class, AccountController.class})
    public static class Pages {

        @ExceptionHandler(ValidationException.class)
        @ResponseStatus(HttpStatus.BAD_REQUEST)
        public String validation(ValidationException e, Model model) {
            model.addAttribute("status", 400);
            model.addAttribute("message", String.join("; ", e.getErrors()));
            return "error";
        }

        @ExceptionHandler(NotFoundException.class)
        @ResponseStatus(HttpStatus.NOT_FOUND)
        public String notFound(NotFoundException e, Model model) {
            model.addAttribute("status", 404);
            model.addAttribute("message", e.getMessage());
            return "error";
        }

        @ExceptionHandler(AccessDeniedException.class)
        @ResponseStatus(HttpStatus.FORBIDDEN)
        public String denied(AccessDeniedException e, Model model) {
            log.debug("Access denied: {}", e.getMessage());
            model.addAttribute("status", 403);
            model.addAttribute("message", e.getMessage());
            return "error";
        }
    }
}
