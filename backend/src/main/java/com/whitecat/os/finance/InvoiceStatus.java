package com.whitecat.os.finance;

import java.util.Set;

public enum InvoiceStatus {
    DRAFT, SENT, PAID, VOID;

    /** DRAFT -> SENT | VOID; SENT -> PAID | DRAFT | VOID; PAID -> SENT (undo); VOID is final. */
    public Set<InvoiceStatus> allowedNext() {
        return switch (this) {
            case DRAFT -> Set.of(SENT, VOID);
            case SENT -> Set.of(PAID, DRAFT, VOID);
            case PAID -> Set.of(SENT);
            case VOID -> Set.of();
        };
    }
}
