package org.crochet.auth.service.impl;

import jakarta.persistence.EntityManagerFactory;
import org.crochet.auth.entity.TokenBlacklist;
import org.crochet.config.properties.AppProperties;
import org.crochet.auth.repository.TokenBlacklistRepository;
import org.crochet.auth.service.TokenBlacklistService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Isolated H2 MySQL-mode transaction test for TokenBlacklistServiceImpl.
 */
class TokenBlacklistServiceImplTest {
    private static LocalContainerEntityManagerFactoryBean factory;
    private static EntityManagerFactory emf;
    private static JpaTransactionManager manager;
    private static TokenBlacklistRepository repository;
    private static TransactionTemplate tx;
    private static JdbcTemplate jdbc;

    private TokenBlacklistService service;

    @BeforeAll
    static void openIsolatedDatabase() {
        var dataSource = new DriverManagerDataSource(
                "jdbc:h2:mem:token-blacklist-" + UUID.randomUUID()
                        + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000",
                "sa",
                ""
        );
        factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setManagedTypes(PersistenceManagedTypes.of(TokenBlacklist.class.getName()));
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "create-drop",
                "hibernate.show_sql", "false",
                "hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"
        ));
        factory.afterPropertiesSet();
        emf = factory.getObject();
        manager = new JpaTransactionManager(emf);
        manager.setDataSource(dataSource);
        manager.afterPropertiesSet();
        tx = new TransactionTemplate(manager);
        repository = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf))
                .getRepository(TokenBlacklistRepository.class);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterAll
    static void closeDatabase() {
        factory.destroy();
    }

    @BeforeEach
    void setUp() {
        tx.executeWithoutResult(status -> repository.deleteAll());
        AuditorAware<String> auditorAware = () -> Optional.of("user-1");
        var appProperties = new AppProperties();
        appProperties.getAuth().setTokenExpirationMs(900_000L);
        service = transactional(new TokenBlacklistServiceImpl(repository, auditorAware, appProperties));
    }

    @Test
    void addTokenToBlacklist_isIdempotentOnRepeatedCalls() {
        var token = "sample.jwt.token";

        service.addTokenToBlacklist(token);
        service.addTokenToBlacklist(token);

        assertThat(service.isTokenBlacklisted(token)).isTrue();
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM token_blacklist WHERE token = ?",
                Integer.class,
                token
        );
        assertThat(count).isEqualTo(1);
    }

    @Test
    void addTokenToBlacklist_isSafeUnderConcurrentCalls() throws Exception {
        var token = "concurrent.jwt.token";
        int threads = 4;
        var ready = new CountDownLatch(threads);
        var start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try (var pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    service.addTokenToBlacklist(token);
                    return null;
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (var future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        }

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM token_blacklist WHERE token = ?",
                Integer.class,
                token
        );
        assertThat(count).isEqualTo(1);
    }

    @Test
    void addTokenToBlacklist_ignoresBlankTokens() {
        service.addTokenToBlacklist(null);
        service.addTokenToBlacklist("   ");

        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM token_blacklist", Integer.class);
        assertThat(count).isZero();
    }

    @Test
    void deleteExpiredBlacklistedTokens_deletesOnlyEntriesOlderThanExpirationPlusBuffer() {
        var now = LocalDateTime.now();
        var twoHoursAgo = Timestamp.valueOf(now.minusHours(2));
        var current = Timestamp.valueOf(now);

        jdbc.update(
                "INSERT INTO token_blacklist (id, token, blacklisted_at, created_by, created_date, last_modified_by, last_modified_date) VALUES (?, ?, ?, ?, ?, ?, ?)",
                "old-id", "expired-blacklisted-token", twoHoursAgo, "user-1", twoHoursAgo, "user-1", twoHoursAgo
        );
        jdbc.update(
                "INSERT INTO token_blacklist (id, token, blacklisted_at, created_by, created_date, last_modified_by, last_modified_date) VALUES (?, ?, ?, ?, ?, ?, ?)",
                "new-id", "recent-blacklisted-token", current, "user-1", current, "user-1", current
        );

        int deleted = service.deleteExpiredBlacklistedTokens();

        assertThat(deleted).isEqualTo(1);
        assertThat(service.isTokenBlacklisted("expired-blacklisted-token")).isFalse();
        assertThat(service.isTokenBlacklisted("recent-blacklisted-token")).isTrue();
    }

    @SuppressWarnings("unchecked")
    private static <T> T transactional(T target) {
        var advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        advice.afterPropertiesSet();
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(advice);
        return (T) proxy.getProxy();
    }
}
