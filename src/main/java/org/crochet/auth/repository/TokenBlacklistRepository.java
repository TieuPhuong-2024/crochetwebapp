package org.crochet.auth.repository;

import org.crochet.auth.entity.TokenBlacklist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface TokenBlacklistRepository extends JpaRepository<TokenBlacklist, String> {
    Optional<TokenBlacklist> findByToken(String token);

    @Modifying
    @Query(value = """
            INSERT INTO token_blacklist
                (id, token, blacklisted_at, created_by, created_date, last_modified_by, last_modified_date)
            VALUES (:id, :token, :now, :actor, :now, :actor, :now)
            ON DUPLICATE KEY UPDATE blacklisted_at = blacklisted_at
            """, nativeQuery = true)
    void insertIfAbsent(@Param("id") String id,
                        @Param("token") String token,
                        @Param("now") LocalDateTime now,
                        @Param("actor") String actor);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM TokenBlacklist t WHERE t.blacklistedAt < :cutoff")
    int deleteByBlacklistedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
