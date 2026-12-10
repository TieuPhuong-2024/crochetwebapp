package org.crochet.auth.service;

import org.crochet.auth.entity.ConfirmationToken;
import org.crochet.user.entity.User;

import java.time.LocalDateTime;

public interface ConfirmTokenService {
    ConfirmationToken createOrUpdate(User user);

    void updateConfirmedAt(String token, LocalDateTime dateTime);

    ConfirmationToken getToken(String token);

    void deleteExpiredOrConfirmedTokens();
}
