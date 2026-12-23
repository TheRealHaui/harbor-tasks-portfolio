package org.timetracker.analysis;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.timetracker.time.EntrySource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * What the user clicked together in the analysis view. Serialized as JSON into
 * saved_query.definition_json, so be careful when renaming fields or enum constants
 * (existing saved queries would no longer load).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record QueryDefinition(
        Mode mode,
        List<Dimension> dimensions,
        List<Measure> measures,
        List<DetailColumn> columns,
        Dimension pivot,
        Filters filters,
        List<SortSpec> sort,
        Integer limit) {

    public enum Mode { AGGREGATE, DETAIL }

    public enum Direction { ASC, DESC }

    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Filters(
            PeriodPreset period,
            LocalDate from,
            LocalDate to,
            List<Long> userIds,
            List<Long> clientIds,
            List<Long> projectIds,
            List<Long> taskIds,
            Boolean billable,
            List<EntrySource> sources,
            String descriptionContains,
            Double minHours) {

        static Filters empty() {
            return new Filters(PeriodPreset.ALL_TIME, null, null, List.of(), List.of(), List.of(), List.of(), null, List.of(), null, null);
        }

        Filters normalized() {
            return new Filters(period == null ? PeriodPreset.ALL_TIME : period, from, to,
                    distinct(userIds), distinct(clientIds), distinct(projectIds), distinct(taskIds),
                    billable, distinct(sources),
                    descriptionContains == null || descriptionContains.isBlank() ? null : descriptionContains.trim(),
                    minHours);
        }
    }

    public record SortSpec(String field, Direction dir) {
    }

    /** Fills defaults, removes duplicates. Does not validate - see {@link QuerySqlBuilder}. */
    public QueryDefinition normalized() {
        Mode m = mode == null ? Mode.AGGREGATE : mode;
        return new QueryDefinition(m, distinct(dimensions), distinct(measures), distinct(columns), pivot,
                filters == null ? Filters.empty() : filters.normalized(),
                sort == null ? List.of() : sort.stream().filter(s -> s != null && s.field() != null).toList(),
                limit);
    }

    private static <T> List<T> distinct(List<T> list) {
        if (list == null) {
            return List.of();
        }
        return new ArrayList<>(new LinkedHashSet<>(list.stream().filter(java.util.Objects::nonNull).toList()));
    }
}
