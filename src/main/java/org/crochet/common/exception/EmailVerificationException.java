package org.crochet.common.exception;

public class EmailVerificationException extends DecoratedRuntimeException {
    public EmailVerificationException(String message) {
        super(message);
    }

    public EmailVerificationException(String message, int messageCode) {
        super(message, messageCode);
    }
}
