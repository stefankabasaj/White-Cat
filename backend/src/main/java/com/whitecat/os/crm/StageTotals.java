package com.whitecat.os.crm;

import java.math.BigDecimal;
import java.util.UUID;

/** Per-stage aggregate used by the board. Boxed types keep JPQL constructor resolution unambiguous. */
public record StageTotals(UUID stageId, Long count, BigDecimal total) {
}
