package com.whitecat.os.ai;

/** PENDING -> APPROVED (claimed) -> EXECUTED | FAILED, or PENDING -> REJECTED. Never goes back to PENDING. */
public enum AiActionStatus {
    PENDING, APPROVED, EXECUTED, REJECTED, FAILED
}
