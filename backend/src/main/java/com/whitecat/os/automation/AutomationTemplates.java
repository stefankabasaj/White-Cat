package com.whitecat.os.automation;

/**
 * Renders a rule's task title. Pure and dependency-free so it is unit-testable on its own. Placeholders:
 * {number} (invoice number), {client} (company name, "client" when none) and {days} (days overdue).
 * Substituted values are stripped of control characters and angle brackets, and the result is capped at the
 * task title limit, so data from an invoice can never break the column or smuggle markup into a title.
 */
public final class AutomationTemplates {

    public static final int MAX_TITLE = 200;

    private AutomationTemplates() {
    }

    public static String renderTitle(String template, String number, String client, long daysOverdue) {
        String title = template
                .replace("{number}", clean(number))
                .replace("{client}", client == null || client.isBlank() ? "client" : clean(client))
                .replace("{days}", Long.toString(Math.max(daysOverdue, 0)));
        title = title.strip();
        if (title.length() > MAX_TITLE) {
            title = title.substring(0, MAX_TITLE).strip();
        }
        return title.isEmpty() ? "Follow up on overdue invoice" : title;
    }

    static String clean(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\p{Cntrl}<>]", " ").replaceAll("\\s+", " ").strip();
    }
}
