package com.whitecat.os.automation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AutomationTemplatesTest {

    @Test
    void substitutesPlaceholders() {
        assertThat(AutomationTemplates.renderTitle("Chase {number} ({client}) - {days}d", "INV-0007", "Acme", 12))
                .isEqualTo("Chase INV-0007 (Acme) - 12d");
    }

    @Test
    void missingClientFallsBackToGenericWord() {
        assertThat(AutomationTemplates.renderTitle("Call {client}", "INV-1", null, 3)).isEqualTo("Call client");
        assertThat(AutomationTemplates.renderTitle("Call {client}", "INV-1", "  ", 3)).isEqualTo("Call client");
    }

    @Test
    void substitutedValuesCannotCarryMarkupOrControlCharacters() {
        String title = AutomationTemplates.renderTitle("Chase {client}", "INV-1", "<script>x</script>\nEvil\t", 1);
        assertThat(title).doesNotContain("<").doesNotContain(">").doesNotContain("\n").doesNotContain("\t");
        assertThat(title).contains("Evil");
    }

    @Test
    void resultIsCappedAndNeverEmpty() {
        assertThat(AutomationTemplates.renderTitle("x".repeat(500), "INV-1", "A", 1)).hasSize(200);
        assertThat(AutomationTemplates.renderTitle("   ", "INV-1", "A", 1)).isEqualTo("Follow up on overdue invoice");
    }

    @Test
    void negativeDaysNeverRenderNegative() {
        assertThat(AutomationTemplates.renderTitle("{days}", "INV-1", "A", -5)).isEqualTo("0");
    }
}
