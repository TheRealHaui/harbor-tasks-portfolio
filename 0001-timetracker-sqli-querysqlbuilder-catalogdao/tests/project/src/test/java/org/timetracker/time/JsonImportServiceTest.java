package org.timetracker.time;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.timetracker.common.NotFoundException;
import org.timetracker.support.IntegrationTest;
import org.timetracker.user.Role;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonImportServiceTest extends IntegrationTest {

    @Autowired
    JsonImportService importService;
    @Autowired
    TimeEntryDao timeEntryDao;

    long alice;
    long bob;

    @BeforeEach
    void setUp() {
        alice = data.user("alice", Role.USER);
        bob = data.user("bob", Role.USER);
        long acme = data.client("ACME Corp");
        long web = data.project(acme, "Website Relaunch", true);
        data.task(web, "Backend");
        long internal = data.client("Internal");
        data.project(internal, "Administration", false);
        data.project(internal, "Training", false);
    }

    private List<TimeEntry> entries(long user) {
        return timeEntryDao.findForUser(user, LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1));
    }

    @Test
    void importsTheShippedSampleFile() throws Exception {
        String json = new ClassPathResource("static/import-sample.json").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        ImportResult r = importService.importJson(alice, json, "sample.json", false);

        assertThat(r.errors()).isEmpty();
        assertThat(r.total()).isEqualTo(3);
        assertThat(r.batchId()).isNotNull();
        assertThat(r.totalSeconds()).isEqualTo(3 * 3600 + 1800 + 4500 + 2700);
        List<TimeEntry> list = entries(alice);
        assertThat(list).hasSize(3).allMatch(e -> e.source() == EntrySource.IMPORT);
        TimeEntry admin = list.stream().filter(e -> e.projectName().equals("Administration")).findFirst().orElseThrow();
        assertThat(admin.billable()).isFalse();
        assertThat(importService.batches(alice)).singleElement().satisfies(b -> assertThat(b.entryCount()).isEqualTo(3));
    }

    @Test
    void topLevelArrayAndCaseInsensitiveNames() {
        ImportResult r = importService.importJson(alice,
                "[{\"date\":\"2026-12-01\",\"start\":\"9:00\",\"end\":\"10:00\",\"client\":\"acme corp\",\"project\":\"WEBSITE RELAUNCH\",\"task\":\"backend\"}]",
                null, false);
        assertThat(r.ok()).isTrue();
        assertThat(entries(alice)).singleElement().satisfies(e -> {
            assertThat(e.taskName()).isEqualTo("Backend");
            assertThat(e.durationSec()).isEqualTo(3600);
        });
    }

    @Test
    void allOrNothing() {
        String json = """
                {"entries": [
                  {"date": "2026-12-01", "duration": "1:00", "client": "ACME Corp", "project": "Website Relaunch"},
                  {"date": "2026-13-01", "duration": "1:00", "client": "ACME Corp", "project": "Website Relaunch"},
                  {"date": "2026-12-02", "duration": "1:00", "client": "Nope", "project": "Website Relaunch"},
                  {"date": "2026-12-02", "duration": "1:00", "durationMinutes": 60, "client": "ACME Corp", "project": "Website Relaunch"},
                  {"date": "2026-12-02", "duration": "1:00", "client": "ACME Corp", "project": "Website Relaunch", "descripton": "typo"},
                  {"date": "2026-12-02", "duration": "1:00", "client": "ACME Corp", "project": "Website Relaunch", "task": "Frontend"}
                ]}""";
        ImportResult r = importService.importJson(alice, json, "x.json", false);

        assertThat(r.ok()).isFalse();
        assertThat(r.batchId()).isNull();
        assertThat(r.errors()).hasSize(5);
        assertThat(r.errors().get(0)).startsWith("Entry #2:").contains("yyyy-MM-dd");
        assertThat(r.errors().get(1)).startsWith("Entry #3:").contains("Unknown client 'Nope'");
        assertThat(r.errors().get(2)).startsWith("Entry #4:").contains("not both");
        assertThat(r.errors().get(3)).startsWith("Entry #5:").contains("Unknown field 'descripton'");
        assertThat(r.errors().get(4)).startsWith("Entry #6:").contains("Unknown task 'Frontend'");
        assertThat(entries(alice)).isEmpty();
        assertThat(importService.batches(alice)).isEmpty();
    }

    @Test
    void overlapsInsideTheFileAreDetected() {
        String json = """
                [{"date": "2026-12-01", "start": "09:00", "end": "11:00", "client": "ACME Corp", "project": "Website Relaunch"},
                 {"date": "2026-12-01", "start": "10:00", "end": "12:00", "client": "ACME Corp", "project": "Website Relaunch"}]""";
        ImportResult r = importService.importJson(alice, json, null, false);
        assertThat(r.errors()).singleElement().asString().startsWith("Entry #2: Overlaps");
        assertThat(entries(alice)).isEmpty();
    }

    @Test
    void dryRunSavesNothing() {
        ImportResult r = importService.importJson(alice,
                "[{\"date\":\"2026-12-01\",\"durationMinutes\":90,\"client\":\"ACME Corp\",\"project\":\"Website Relaunch\"}]", null, true);
        assertThat(r.ok()).isTrue();
        assertThat(r.dryRun()).isTrue();
        assertThat(r.totalSeconds()).isEqualTo(5400);
        assertThat(entries(alice)).isEmpty();
        assertThat(importService.batches(alice)).isEmpty();
    }

    @Test
    void brokenFiles() {
        assertThat(importService.importJson(alice, "{not json", null, false).errors()).singleElement().asString().contains("not valid JSON");
        assertThat(importService.importJson(alice, "{\"foo\": 1}", null, false).errors()).singleElement().asString().contains("entries");
        assertThat(importService.importJson(alice, "[]", null, false).errors()).singleElement().asString().contains("no entries");
        assertThat(importService.importJson(alice, "[42]", null, false).errors()).singleElement().asString().startsWith("Entry #1:");
    }

    @Test
    void undoRemovesTheBatchOnlyForItsOwner() {
        ImportResult r = importService.importJson(alice,
                "[{\"date\":\"2026-12-01\",\"durationMinutes\":90,\"client\":\"ACME Corp\",\"project\":\"Website Relaunch\"}]", null, false);
        data.entry(alice, timeEntryDao.findForUser(alice, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)).get(0).projectId(),
                null, LocalDate.of(2026, 12, 3), null, 30, true, "manual one");

        assertThatThrownBy(() -> importService.undo(bob, r.batchId())).isInstanceOf(NotFoundException.class);
        assertThat(importService.undo(alice, r.batchId())).isEqualTo(1);
        assertThat(entries(alice)).singleElement().satisfies(e -> assertThat(e.description()).isEqualTo("manual one"));
    }
}
