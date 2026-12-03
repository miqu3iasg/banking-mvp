package com.miqu3iasg.banking.boleto.domain;

import java.util.Set;

/** Lifecycle status of a boleto. */
public enum BoletoStatus {
    /** The PENDING. */
    PENDING {
        @Override
        public Set<BoletoStatus> allowedTransitions() {
            return Set.of(PAID, EXPIRED);
        }
    },
    /** The PAID. */
    PAID {
        @Override
        public Set<BoletoStatus> allowedTransitions() {
            return Set.of();
        }
    },
    /** The EXPIRED. */
    EXPIRED {
        @Override
        public Set<BoletoStatus> allowedTransitions() {
            return Set.of();
        }
    };

    public abstract Set<BoletoStatus> allowedTransitions();

    public boolean canTransitionTo(BoletoStatus target) {
        return allowedTransitions().contains(target);
    }
}
