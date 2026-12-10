package org.crochet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = CrochetApplication.class)
@ActiveProfiles("test")
public class CrochetApplicationTests {

    @Test
    public void contextLoads() {
    }

}
