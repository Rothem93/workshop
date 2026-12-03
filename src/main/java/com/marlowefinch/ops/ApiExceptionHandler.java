package com.marlowefinch.ops;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps invalid query parameters to {@code 400 {"errors": [...]}}. */
@RestControllerAdvice
public class ApiExceptionHandler {

    /** The 400 response body. */
    public record ErrorResponse(List<String> errors) {
    }

    @ExceptionHandler(InvalidQueryParametersException.class)
    public ResponseEntity<ErrorResponse> invalidQueryParameters(InvalidQueryParametersException e) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorResponse(e.errors()));
    }
}
