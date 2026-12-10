package org.crochet.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import org.crochet.common.entity.BaseEntity;
import org.crochet.user.entity.User;

@Getter
@Setter
@Entity
@Table(name = "confirmation_token")
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class ConfirmationToken extends BaseEntity {
    @Column(name = "token",
            unique = true,
            nullable = false,
            updatable = false)
    private String token;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", referencedColumnName = "id", nullable = false)
    private User user;
}
