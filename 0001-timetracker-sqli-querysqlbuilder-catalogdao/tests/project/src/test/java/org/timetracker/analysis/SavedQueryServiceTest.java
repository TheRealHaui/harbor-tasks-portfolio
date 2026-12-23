package org.timetracker.analysis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.timetracker.analysis.QueryDefinition.Filters;
import org.timetracker.analysis.QueryDefinition.Mode;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.support.IntegrationTest;
import org.timetracker.user.Role;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SavedQueryServiceTest extends IntegrationTest {

    @Autowired
    SavedQueryService service;

    long erik;
    long eva;
    long admin;

    static final QueryDefinition DEF = new QueryDefinition(Mode.AGGREGATE, List.of(Dimension.CLIENT, Dimension.MONTH),
            List.of(Measure.HOURS), null, Dimension.MONTH,
            new Filters(PeriodPreset.CUSTOM, LocalDate.of(2026, 1, 1), null, List.of(1L), null, null, null, true, null, "x", null),
            null, 100);

    @BeforeEach
    void setUp() {
        erik = data.user("erik", Role.EXPORTER);
        eva = data.user("eva", Role.EXPORTER);
        admin = data.user("boss", Role.ADMIN);
    }

    @Test
    void saveAndLoadRoundTrip() {
        long id = service.save(null, erik, false, " Monthly ", "per client", false, DEF);
        SavedQuery q = service.get(id, erik, false);
        assertThat(q.name()).isEqualTo("Monthly");
        assertThat(q.ownerName()).isEqualTo("Erik");
        QueryDefinition loaded = service.definition(q);
        assertThat(loaded.normalized()).isEqualTo(DEF.normalized());
        assertThat(loaded.filters().from()).isEqualTo(LocalDate.of(2026, 1, 1));
    }

    @Test
    void privateQueriesAreInvisibleToOthersSharedOnesAreReadOnly() {
        long priv = service.save(null, erik, false, "mine", null, false, DEF);
        long shared = service.save(null, erik, false, "ours", null, true, DEF);

        assertThat(service.visibleTo(eva, false)).extracting(SavedQuery::name).containsExactly("ours");
        assertThatThrownBy(() -> service.get(priv, eva, false)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.save(shared, eva, false, "hijack", null, true, DEF)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(shared, eva, false)).isInstanceOf(AccessDeniedException.class);

        // admins see and manage everything
        assertThat(service.visibleTo(admin, true)).hasSize(2);
        service.save(priv, admin, true, "renamed by admin", null, false, DEF);
        assertThat(service.get(priv, erik, false).name()).isEqualTo("renamed by admin");
        service.delete(priv, admin, true);
        assertThat(service.visibleTo(erik, false)).extracting(SavedQuery::name).containsExactly("ours");
    }

    @Test
    void namesAreUniquePerOwner() {
        service.save(null, erik, false, "Report", null, false, DEF);
        assertThatThrownBy(() -> service.save(null, erik, false, "Report", null, false, DEF))
                .isInstanceOf(ValidationException.class).hasMessageContaining("already have");
        // another user may use the same name
        service.save(null, eva, false, "Report", null, false, DEF);
    }

    @Test
    void invalidDefinitionsAreNotSaved() {
        QueryDefinition bad = new QueryDefinition(Mode.AGGREGATE, List.of(Dimension.USER), List.of(), null, null, null, null, null);
        assertThatThrownBy(() -> service.save(null, erik, false, "bad", null, false, bad)).hasMessageContaining("measure");
        assertThatThrownBy(() -> service.save(null, erik, false, " ", null, false, DEF)).hasMessageContaining("Name is required");
    }

    @Test
    void brokenStoredJsonGivesAReadableError() {
        long id = service.save(null, erik, false, "old", null, false, DEF);
        db.update("UPDATE saved_query SET definition_json = ? WHERE id = ?", "{\"mode\":\"AGGREGATE\",\"dimensions\":[\"GONE\"]}", id);
        SavedQuery q = service.get(id, erik, false);
        assertThatThrownBy(() -> service.definition(q)).isInstanceOf(ValidationException.class).hasMessageContaining("can no longer be read");
    }
}
