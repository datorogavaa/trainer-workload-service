package com.epam.gym.workload.exception;

import com.epam.gym.workload.dto.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.validation.FieldError;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsNotFoundTo404WithExceptionMessage() {
        var response = handler.notFound(new NotFoundException("trainer missing"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(new ErrorResponse(404, "trainer missing"), response.getBody());
    }

    @Test
    void mapsValidationErrorsToBadRequest() {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError(
                "request", "trainerUsername", null, false, null, null, "must not be blank"));
        bindingResult.addError(new FieldError(
                "request", "trainingDuration", null, false, null, null, "must be greater than 0"));
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(mock(MethodParameter.class), bindingResult);

        var response = handler.invalid(exception);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("trainerUsername: must not be blank; trainingDuration: must be greater than 0",
                response.getBody().message());
    }

    @Test
    void mapsMalformedBodyToBadRequest() {
        var response = handler.unreadable(new HttpMessageNotReadableException("bad json"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(new ErrorResponse(400, "Malformed request body"), response.getBody());
    }

    @Test
    void hidesUnexpectedExceptionDetails() {
        var response = handler.generic(new IllegalStateException("internal detail"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(new ErrorResponse(500, "Internal server error"), response.getBody());
    }
}
