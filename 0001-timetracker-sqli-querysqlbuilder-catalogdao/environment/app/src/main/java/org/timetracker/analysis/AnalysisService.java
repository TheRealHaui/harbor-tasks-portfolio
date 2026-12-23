package org.timetracker.analysis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.timetracker.analysis.QueryDefinition.Filters;
import org.timetracker.analysis.QueryDefinition.Mode;
import org.timetracker.catalog.CatalogDao;
import org.timetracker.catalog.Client;
import org.timetracker.catalog.Project;
import org.timetracker.catalog.Task;
import org.timetracker.common.Durations;
import org.timetracker.config.AppProperties;
import org.timetracker.db.Db;
import org.timetracker.user.User;
import org.timetracker.user.UserDao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final Db db;
    private final Clock clock;
    private final AppProperties props;
    private final UserDao userDao;
    private final CatalogDao catalogDao;
    private final QuerySqlBuilder builder = new QuerySqlBuilder();

    public AnalysisService(Db db, Clock clock, AppProperties props, UserDao userDao, CatalogDao catalogDao) {
        this.db = db;
        this.clock = clock;
        this.props = props;
        this.userDao = userDao;
        this.catalogDao = catalogDao;
    }

    public QueryResult preview(QueryDefinition def) {
        return run(def, props.getAnalysis().getPreviewLimit());
    }

    public QueryResult runForExport(QueryDefinition def) {
        return run(def, props.getAnalysis().getExportLimit());
    }

    /** Validates the definition without touching the data. Throws ValidationException. */
    public void validate(QueryDefinition def) {
        builder.build(def, LocalDate.now(clock), 1);
    }

    QueryResult run(QueryDefinition def, int maxRows) {
        long started = System.currentTimeMillis();
        BuiltQuery q = builder.build(def, LocalDate.now(clock), maxRows);
        int width = q.columns().size();
        List<List<Object>> rows = db.query(q.sql(), rs -> readRow(rs, width), q.params().toArray());
        List<String> description = describe(q.definition(), q.range());

        QueryResult result;
        if (q.pivot()) {
            Pivoter.PivotResult p = Pivoter.pivot(q.columns(), rows, q.definition().measures().get(0), q.rowLimit());
            result = new QueryResult(p.columns(), p.rows(), p.totals(), p.truncated(), description);
        } else {
            boolean truncated = rows.size() > q.rowLimit();
            if (truncated) {
                rows = new ArrayList<>(rows.subList(0, q.rowLimit()));
            }
            result = new QueryResult(q.columns(), rows, totals(q), truncated, description);
        }
        log.debug("Analysis query returned {} rows in {} ms: {}", result.rows().size(), System.currentTimeMillis() - started, q.sql());
        return result;
    }

    private List<Object> totals(BuiltQuery q) {
        if (q.totalsSql() == null) {
            return null;
        }
        if (q.definition().mode() == Mode.DETAIL) {
            List<Object> t = db.queryOne(q.totalsSql(), rs -> readRow(rs, 2), q.totalsParams().toArray()).orElseThrow();
            long count = t.get(0) == null ? 0 : ((Number) t.get(0)).longValue();
            long seconds = t.get(1) == null ? 0 : ((Number) t.get(1)).longValue();
            List<Object> totals = new ArrayList<>();
            for (int i = 0; i < q.columns().size(); i++) {
                String key = q.columns().get(i).key();
                if (key.equals(DetailColumn.HOURS.name())) {
                    totals.add(Durations.hours(seconds).doubleValue());
                } else if (key.equals(DetailColumn.DURATION.name())) {
                    totals.add(Durations.hm(seconds));
                } else {
                    totals.add(null);
                }
            }
            // put the label into the first column that is not used by a total
            for (int i = 0; i < totals.size(); i++) {
                if (totals.get(i) == null) {
                    totals.set(i, "Total (" + count + " entries)");
                    break;
                }
            }
            return totals;
        }
        int measures = q.definition().measures().size();
        List<Object> values = db.queryOne(q.totalsSql(), rs -> readRow(rs, measures), q.totalsParams().toArray()).orElseThrow();
        int dims = q.columns().size() - measures;
        List<Object> totals = new ArrayList<>();
        for (int i = 0; i < dims; i++) {
            totals.add(i == 0 ? "Total" : null);
        }
        totals.addAll(values);
        return totals;
    }

    static List<Object> readRow(ResultSet rs, int width) throws SQLException {
        List<Object> row = new ArrayList<>(width);
        for (int i = 1; i <= width; i++) {
            Object v = rs.getObject(i);
            if (v instanceof Integer n) {
                v = n.longValue();
            } else if (v instanceof Float fl) {
                v = fl.doubleValue();
            }
            row.add(v);
        }
        return row;
    }

    /** Human readable lines describing a query, used in exports. */
    public List<String> describe(QueryDefinition raw, PeriodPreset.DateRange range) {
        QueryDefinition def = raw.normalized();
        Filters f = def.filters();
        List<String> lines = new ArrayList<>();
        lines.add("Period: " + f.period().label() + (f.period() == PeriodPreset.ALL_TIME ? "" : " (" + range + ")"));
        if (def.mode() == Mode.AGGREGATE) {
            if (!def.dimensions().isEmpty()) {
                lines.add("Grouped by: " + def.dimensions().stream().map(Dimension::label).collect(Collectors.joining(", ")));
            }
            if (def.pivot() != null) {
                lines.add("Pivot: " + def.pivot().label() + " as columns");
            }
            lines.add("Measures: " + def.measures().stream().map(Measure::label).collect(Collectors.joining(", ")));
        } else {
            lines.add("Detail list (one row per entry)");
        }
        if (!f.userIds().isEmpty()) {
            Map<Long, String> names = userDao.findAll().stream().collect(Collectors.toMap(User::getId, User::getDisplayName));
            lines.add("Users: " + names(f.userIds(), names));
        }
        if (!f.clientIds().isEmpty()) {
            lines.add("Clients: " + names(f.clientIds(), map(catalogDao.findClients(), Client::id, Client::name)));
        }
        if (!f.projectIds().isEmpty()) {
            lines.add("Projects: " + names(f.projectIds(), map(catalogDao.findProjects(), Project::id, Project::label)));
        }
        if (!f.taskIds().isEmpty()) {
            lines.add("Tasks: " + names(f.taskIds(), map(catalogDao.findTasks(), Task::id, Task::name)));
        }
        if (f.billable() != null) {
            lines.add("Billable: " + (f.billable() ? "only billable" : "only non-billable"));
        }
        if (!f.sources().isEmpty()) {
            lines.add("Source: " + f.sources().stream().map(Enum::name).collect(Collectors.joining(", ")));
        }
        if (f.descriptionContains() != null) {
            lines.add("Description contains: \"" + f.descriptionContains() + "\"");
        }
        if (f.minHours() != null && def.mode() == Mode.AGGREGATE) {
            lines.add("Only groups with at least " + f.minHours() + " hours");
        }
        lines.add("Running timers are not included.");
        return lines;
    }

    private static <T> Map<Long, String> map(List<T> list, Function<T, Long> id, Function<T, String> name) {
        return list.stream().collect(Collectors.toMap(id, name, (a, b) -> a));
    }

    private static String names(List<Long> ids, Map<Long, String> names) {
        return ids.stream().map(id -> names.getOrDefault(id, "#" + id + " (deleted)")).collect(Collectors.joining(", "));
    }

    /** Metadata for the UI: everything that can be selected. */
    public Map<String, Object> metadata() {
        return Map.of(
                "dimensions", Arrays.stream(Dimension.values()).map(d -> Map.of("key", d.name(), "label", d.label())).toList(),
                "measures", Arrays.stream(Measure.values()).map(m -> Map.of("key", m.name(), "label", m.label())).toList(),
                "columns", Arrays.stream(DetailColumn.values()).map(c -> Map.of("key", c.name(), "label", c.label())).toList(),
                "periods", Arrays.stream(PeriodPreset.values()).map(p -> Map.of("key", p.name(), "label", p.label())).toList(),
                "users", userDao.findAll().stream().map(u -> Map.of("id", u.getId(), "label", u.getDisplayName()
                        + (u.isActive() ? "" : " (inactive)"))).toList(),
                "clients", catalogDao.findClients().stream().map(c -> Map.of("id", c.id(), "label", c.name()
                        + (c.active() ? "" : " (inactive)"))).toList(),
                "projects", catalogDao.findProjects().stream().map(p -> Map.of("id", p.id(), "clientId", p.clientId(),
                        "label", p.label() + (p.active() ? "" : " (inactive)"))).toList(),
                "tasks", taskMetadata());
    }

    private List<Map<String, Object>> taskMetadata() {
        Map<Long, Project> projects = catalogDao.findProjects().stream().collect(Collectors.toMap(Project::id, p -> p));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Task t : catalogDao.findTasks()) {
            Project p = projects.get(t.projectId());
            list.add(Map.of("id", t.id(), "projectId", t.projectId(),
                    "label", (p == null ? "?" : p.label()) + " / " + t.name() + (t.active() ? "" : " (inactive)")));
        }
        return list;
    }
}
