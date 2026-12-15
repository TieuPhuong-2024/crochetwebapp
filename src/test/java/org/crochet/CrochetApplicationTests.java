package org.crochet;

import org.crochet.config.properties.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = CrochetApplication.class)
@ActiveProfiles("test")
public class CrochetApplicationTests {

    @Autowired
    private AppProperties appProperties;

    @Test
    public void contextLoads() {
    }

    @Test
    public void defaultRefreshTokenExpirationIsThirtyDays() {
        assertThat(appProperties.getAuth().getRefreshTokenExpirationMs()).isEqualTo(2_592_000_000L);
    }

    @Test
    public void rememberMeRefreshTokenExpirationIsNinetyDays() {
        assertThat(appProperties.getAuth().getRefreshTokenRememberMeExpirationMs()).isEqualTo(7_776_000_000L);
    }

}
