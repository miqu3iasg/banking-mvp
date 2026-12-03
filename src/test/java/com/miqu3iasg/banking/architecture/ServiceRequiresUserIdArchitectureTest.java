package com.miqu3iasg.banking.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.miqu3iasg.banking.account.service.AccountService;
import com.miqu3iasg.banking.boleto.service.BoletoService;
import com.miqu3iasg.banking.pix.service.PixService;
import com.miqu3iasg.banking.transaction.service.DepositService;
import com.miqu3iasg.banking.transaction.service.TransactionHistoryService;
import com.miqu3iasg.banking.transaction.service.TransferService;
import com.miqu3iasg.banking.transaction.service.WithdrawalService;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Architecture: public service methods that perform lookup or mutation of user-owned resources must
 * require parameter {@code UUID userId}. No overload without userId may bypass ownership checks.
 */
class ServiceRequiresUserIdArchitectureTest {

    @Test
    void accountServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(AccountService.class, "findById");
        assertPublicMethodHasUserIdParameter(AccountService.class, "applyStatusAction");
    }

    @Test
    void transferServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(TransferService.class, "transfer");
    }

    @Test
    void depositServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(DepositService.class, "deposit");
    }

    @Test
    void withdrawalServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(WithdrawalService.class, "withdraw");
    }

    @Test
    void pixServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(PixService.class, "createCharge");
        assertPublicMethodHasUserIdParameter(PixService.class, "getCharge");
        assertPublicMethodHasUserIdParameter(PixService.class, "cancelCharge");
    }

    @Test
    void boletoServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(BoletoService.class, "issue");
        assertPublicMethodHasUserIdParameter(BoletoService.class, "findById");
    }

    @Test
    void transactionHistoryServiceMethodsRequireUserId() {
        assertPublicMethodHasUserIdParameter(TransactionHistoryService.class, "findTransactions");
    }

    private void assertPublicMethodHasUserIdParameter(Class<?> clazz, String methodName) {
        List<Method> matching = new ArrayList<>();
        for (Method m : clazz.getDeclaredMethods()) {
            if (m.getName().equals(methodName)
                    && java.lang.reflect.Modifier.isPublic(m.getModifiers())) {
                matching.add(m);
            }
        }

        assertThat(matching)
                .describedAs(
                        "Class %s must expose public method %s()",
                        clazz.getSimpleName(), methodName)
                .isNotEmpty();

        for (Method m : matching) {
            boolean hasUserId =
                    java.util.Arrays.stream(m.getParameterTypes())
                            .anyMatch(java.util.UUID.class::equals);
            assertThat(hasUserId)
                    .describedAs(
                            "Public method %s.%s() must require parameter UUID userId",
                            clazz.getSimpleName(), methodName)
                    .isTrue();
        }
    }
}
