package org.crochet.infrastructure.email;

public interface EmailSender {
    void send(String to, String subject, String content);
}
