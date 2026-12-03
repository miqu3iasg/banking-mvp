package com.miqu3iasg.banking_mvp;

import com.miqu3iasg.banking.BankingMvpApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Class BankingMvpApplicationTests. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(classes = BankingMvpApplication.class)
class BankingMvpApplicationTests {

    @Test
    void contextLoads() {}
}
