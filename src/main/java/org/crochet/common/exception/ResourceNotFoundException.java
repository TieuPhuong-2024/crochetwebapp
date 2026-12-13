package org.crochet.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class ResourceNotFoundException extends DecoratedRuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }

    public ResourceNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public ResourceNotFoundException(String message, int messageCode) {
        super(message, messageCode);
    }

    public ResourceNotFoundException(String message, Throwable cause, int messageCode) {
        super(message, cause, messageCode);
    }
}
