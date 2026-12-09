package com.whitecat.os.billing;

/** Commercial plans. Limits are enforced in code (seat limit gates invitations). */
public enum Plan {
    FREE("Free", 3),
    TEAM("Team", 15),
    BUSINESS("Business", 100);

    private final String label;
    private final int seats;

    Plan(String label, int seats) {
        this.label = label;
        this.seats = seats;
    }

    public String getLabel() {
        return label;
    }

    public int getSeats() {
        return seats;
    }
}
