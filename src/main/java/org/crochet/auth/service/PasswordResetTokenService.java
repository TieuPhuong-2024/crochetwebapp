package org.crochet.auth.service;

import org.crochet.auth.entity.PasswordResetToken;
import org.crochet.user.entity.User;

public interface PasswordResetTokenService {
    PasswordResetToken createOrUpdatePasswordResetToken(User user);

    String getEmailByToken(String token);

    void deletePasswordToken(PasswordResetToken token);

    PasswordResetToken getPasswordResetToken(String token);
}
