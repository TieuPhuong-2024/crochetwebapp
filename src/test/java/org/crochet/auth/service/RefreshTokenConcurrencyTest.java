package org.crochet.auth.service;

import org.crochet.CrochetApplication;
import org.crochet.auth.repository.RefreshTokenRepository;
import org.crochet.user.entity.User;
import org.crochet.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = CrochetApplication.class)
@ActiveProfiles("test")
class RefreshTokenConcurrencyTest {
    @Autowired private RefreshTokenService refreshTokenService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;

    @Test
    void concurrentRequestsReturnOneReplacementAndKeepItActive() throws Exception {
        var user = userRepository.save(User.builder()
                .name("Refresh test").email("refresh-concurrency@example.test").password("unused").build());
        var original = refreshTokenService.createRefreshToken(user.getId());
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> refreshWhenReleased(original.getToken(), ready, start));
            var second = executor.submit(() -> refreshWhenReleased(original.getToken(), ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            var replacement = first.get(10, TimeUnit.SECONDS);
            assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(replacement);
            assertThat(refreshTokenRepository.findAllValidRefreshTokenByUserId(user.getId()))
                    .singleElement().satisfies(token -> assertThat(token.getToken()).isEqualTo(replacement));
        } finally {
            refreshTokenRepository.findByToken(original.getToken()).ifPresent(token -> {
                if (token.getReplacementToken() != null) {
                    refreshTokenRepository.findByToken(token.getReplacementToken())
                            .ifPresent(refreshTokenRepository::delete);
                }
                refreshTokenRepository.delete(token);
            });
            userRepository.deleteById(user.getId());
        }
    }

    private String refreshWhenReleased(String token, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent refresh did not start");
        }
        return refreshTokenService.rotateRefreshToken(token).getToken();
    }
}
