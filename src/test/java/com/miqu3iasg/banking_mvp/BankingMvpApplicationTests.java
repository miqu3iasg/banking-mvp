package com.miqu3iasg.banking_mvp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Class BankingMvpApplicationTests. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class BankingMvpApplicationTests {

    @Test
    void contextLoads() {}
}
