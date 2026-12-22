package dev.stockflow;

import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

class Conflict extends RuntimeException {
    Conflict(String message) { super(message); }
}

class Missing extends RuntimeException {
    Missing(String kind, long id) { super(kind + " " + id + " was not found."); }
}

@org.springframework.core.annotation.Order(0)
@RestControllerAdvice
class Errors {
    @ExceptionHandler(Missing.class)
    ProblemDetail missing(Missing ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(Conflict.class)
    ProblemDetail conflict(Conflict ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail duplicate() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Check that the SKU is unique.");
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ProblemDetail busy() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Inventory is busy. Refresh and retry.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException ex) {
        var field = ex.getBindingResult().getFieldError();
        String detail = field == null ? "Invalid request" : field.getField() + " " + field.getDefaultMessage();
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }
}
