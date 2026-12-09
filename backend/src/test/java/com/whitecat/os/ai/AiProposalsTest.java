package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.whitecat.os.ai.LlmClient.RawAction;
import com.whitecat.os.project.TaskPriority;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AiProposalsTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 3);
    private final UUID mine = UUID.randomUUID();
    private final UUID foreign = UUID.randomUUID();
    private final Set<UUID> myProjects = Set.of(mine);

    private RawAction action(String type, String projectId, String title, String priority, String dueDate) {
        return new RawAction(type, projectId, title, "details", priority, dueDate, "because");
    }

    private List<AiProposal> run(RawAction... raw) {
        return AiProposals.sanitize(java.util.Arrays.asList(raw), myProjects::contains, TODAY);
    }

    @Test
    void keepsAWellFormedProposal() {
        List<AiProposal> out = run(action("CREATE_TASK", mine.toString(), "Chase invoice", "HIGH", "2026-11-10"));
        assertThat(out).hasSize(1);
        assertThat(out.get(0).projectId()).isEqualTo(mine);
        assertThat(out.get(0).priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(out.get(0).dueDate()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(out.get(0).reason()).isEqualTo("because");
    }

    @Test
    void dropsProjectsOutsideTheOrganizationAndMadeUpIds() {
        assertThat(run(action("CREATE_TASK", foreign.toString(), "Sneaky", "LOW", null))).isEmpty();
        assertThat(run(action("CREATE_TASK", "not-a-uuid", "Bad id", "LOW", null))).isEmpty();
        assertThat(run(action("CREATE_TASK", null, "No id", "LOW", null))).isEmpty();
    }

    @Test
    void dropsUnknownTypesAndBlankTitles() {
        assertThat(run(action("DELETE_PROJECT", mine.toString(), "Delete everything", "HIGH", null))).isEmpty();
        assertThat(run(action("CREATE_TASK", mine.toString(), "   ", "HIGH", null))).isEmpty();
        assertThat(run(action("CREATE_TASK", mine.toString(), "<>", "HIGH", null))).isEmpty();
        assertThat(run((RawAction) null)).isEmpty();
    }

    @Test
    void defaultsBadPriorityAndDropsBadOrPastDates() {
        AiProposal p = run(action("CREATE_TASK", mine.toString(), "T", "URGENT", "2020-01-01")).get(0);
        assertThat(p.priority()).isEqualTo(TaskPriority.MEDIUM);
        assertThat(p.dueDate()).isNull();
        assertThat(run(action("CREATE_TASK", mine.toString(), "T2", "low", "soon")).get(0).dueDate()).isNull();
        assertThat(run(action("CREATE_TASK", mine.toString(), "T3", "low", null)).get(0).priority()).isEqualTo(TaskPriority.LOW);
    }

    @Test
    void removesDuplicatesAndAngleBrackets() {
        List<AiProposal> out = run(
                action("CREATE_TASK", mine.toString(), "Call <b>client</b>", "LOW", null),
                action("CREATE_TASK", mine.toString(), "call bclient/b", "LOW", null));
        assertThat(out).hasSize(1);
        assertThat(out.get(0).title()).isEqualTo("Call bclient/b");
    }
}
