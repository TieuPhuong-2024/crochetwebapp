package org.crochet.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;
import org.crochet.common.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "token_blacklist")
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class TokenBlacklist extends BaseEntity {
    @Column(name = "token", nullable = false, unique = true)
    private String token;

    @Column(name = "blacklisted_at")
    private LocalDateTime blacklistedAt;
}
