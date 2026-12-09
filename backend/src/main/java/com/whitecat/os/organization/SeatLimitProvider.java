package com.whitecat.os.organization;

import java.util.UUID;

/** Port implemented by the billing module: how many seats the organization's plan allows. */
public interface SeatLimitProvider {

    int seatLimit(UUID organizationId);
}
