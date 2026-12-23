package org.timetracker.time;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.timetracker.catalog.CatalogDao;
import org.timetracker.catalog.Client;
import org.timetracker.catalog.Project;
import org.timetracker.catalog.Task;
import org.timetracker.common.Durations;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.config.AppProperties;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Imports time entries from JSON. All-or-nothing: if a single entry is invalid nothing
 * is stored and all problems are reported. Format: docs/import-format.md
 */
@Service
public class JsonImportService {

    private final TimeEntryService timeEntryService;
    private final TimeEntryDao timeEntryDao;
    private final ImportBatchDao batchDao;
    private final CatalogDao catalogDao;
    private final TransactionTemplate tx;
    private final ObjectReader entryReader;
    private final ObjectMapper mapper;
    private final AppProperties props;
    private final Clock clock;

    public JsonImportService(TimeEntryService timeEntryService, TimeEntryDao timeEntryDao, ImportBatchDao batchDao,
                             CatalogDao catalogDao, PlatformTransactionManager txManager, ObjectMapper mapper,
                             AppProperties props, Clock clock) {
        this.timeEntryService = timeEntryService;
        this.timeEntryDao = timeEntryDao;
        this.batchDao = batchDao;
        this.catalogDao = catalogDao;
        this.tx = new TransactionTemplate(txManager);
        this.mapper = mapper;
        // be strict: a typo like "descripton" should be an error, not silently dropped
        this.entryReader = mapper.readerFor(ImportEntry.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.props = props;
        this.clock = clock;
    }

    public ImportResult importJson(long userId, String json, String fileName, boolean dryRun) {
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (JsonProcessingException e) {
            return failed("File is not valid JSON: " + e.getOriginalMessage()
                    + " (line " + e.getLocation().getLineNr() + ", column " + e.getLocation().getColumnNr() + ")");
        }
        JsonNode entries = root == null ? null : (root.isArray() ? root : root.get("entries"));
        if (entries == null || !entries.isArray()) {
            return failed("Expected a JSON array or an object with an \"entries\" array");
        }
        if (entries.isEmpty()) {
            return failed("The file contains no entries");
        }
        if (entries.size() > props.getImport().getMaxEntries()) {
            return failed("Too many entries (" + entries.size() + "), maximum is " + props.getImport().getMaxEntries());
        }

        Resolver resolver = new Resolver();
        ImportResult result = tx.execute(status -> {
            long batchId = batchDao.insert(userId, fileName, LocalDateTime.now(clock));
            List<String> errors = new ArrayList<>();
            long seconds = 0;
            int ok = 0;
            for (int i = 0; i < entries.size(); i++) {
                String prefix = "Entry #" + (i + 1) + ": ";
                try {
                    EntryInput input = toInput(entries.get(i), resolver);
                    long id = timeEntryService.createImported(userId, input, batchId);
                    seconds += timeEntryDao.findById(id).map(TimeEntry::durationSec).orElse(0L);
                    ok++;
                } catch (ValidationException e) {
                    for (String err : e.getErrors()) {
                        errors.add(prefix + err);
                    }
                }
                if (errors.size() >= 100) {
                    errors.add("Too many errors, stopped checking.");
                    break;
                }
            }
            if (!errors.isEmpty() || dryRun) {
                status.setRollbackOnly();
                return new ImportResult(null, dryRun, entries.size(), errors.isEmpty() ? seconds : 0, errors);
            }
            batchDao.updateCount(batchId, ok);
            return new ImportResult(batchId, false, entries.size(), seconds, errors);
        });
        return result;
    }

    public List<ImportBatch> batches(long userId) {
        return batchDao.findForUser(userId);
    }

    /** Removes an import batch and all entries created by it. */
    @Transactional
    public int undo(long userId, long batchId) {
        ImportBatch b = batchDao.findById(batchId).filter(x -> x.userId() == userId)
                .orElseThrow(() -> new NotFoundException("Import", batchId));
        int count = timeEntryDao.findByBatch(batchId).size();
        batchDao.delete(b.id());
        return count;
    }

    private EntryInput toInput(JsonNode node, Resolver resolver) {
        ImportEntry e;
        try {
            e = entryReader.readValue(node);
        } catch (UnrecognizedPropertyException ex) {
            throw new ValidationException("Unknown field '" + ex.getPropertyName() + "'. Allowed: " + ImportEntry.FIELDS);
        } catch (Exception ex) {
            throw new ValidationException("Invalid entry: " + ex.getMessage().lines().findFirst().orElse(""));
        }
        List<String> errors = new ArrayList<>();
        LocalDate date = null;
        if (e.date() == null) {
            errors.add("'date' is required");
        } else {
            try {
                date = LocalDate.parse(e.date());
            } catch (DateTimeParseException ex) {
                errors.add("'date' must be yyyy-MM-dd, got '" + e.date() + "'");
            }
        }
        LocalTime start = parseTime(e.start(), "start", errors);
        LocalTime end = parseTime(e.end(), "end", errors);
        Long duration = null;
        if (e.duration() != null && e.durationMinutes() != null) {
            errors.add("Use either 'duration' or 'durationMinutes', not both");
        } else if (e.duration() != null) {
            try {
                duration = Durations.parseToSeconds(e.duration());
            } catch (ValidationException ex) {
                errors.addAll(ex.getErrors());
            }
        } else if (e.durationMinutes() != null) {
            duration = e.durationMinutes() * 60L;
        }

        Long projectId = null;
        Long taskId = null;
        try {
            Project p = resolver.project(e.client(), e.project());
            projectId = p.id();
            if (e.task() != null && !e.task().isBlank()) {
                taskId = resolver.task(p, e.task()).id();
            }
        } catch (ValidationException ex) {
            errors.addAll(ex.getErrors());
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return new EntryInput(projectId, taskId, date, start, end, duration, e.description(), e.billable());
    }

    private static LocalTime parseTime(String s, String field, List<String> errors) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(s.length() == 4 ? "0" + s : s); // allow 9:00
        } catch (DateTimeParseException ex) {
            errors.add("'" + field + "' must be HH:mm, got '" + s + "'");
            return null;
        }
    }

    private ImportResult failed(String error) {
        return new ImportResult(null, false, 0, 0, List.of(error));
    }

    /** Caches name lookups for one import run. */
    private class Resolver {
        private final Map<String, Project> projects = new HashMap<>();
        private final Map<String, Task> tasks = new HashMap<>();

        Project project(String clientName, String projectName) {
            if (clientName == null || clientName.isBlank() || projectName == null || projectName.isBlank()) {
                throw new ValidationException("'client' and 'project' are required");
            }
            String key = clientName.trim().toLowerCase(Locale.ROOT) + "\u0000" + projectName.trim().toLowerCase(Locale.ROOT);
            Project cached = projects.get(key);
            if (cached != null) {
                return cached;
            }
            Client c = catalogDao.findClientByName(clientName.trim())
                    .orElseThrow(() -> new ValidationException("Unknown client '" + clientName + "'"));
            Project p = catalogDao.findProjectByName(c.id(), projectName.trim())
                    .orElseThrow(() -> new ValidationException("Unknown project '" + projectName + "' for client '" + c.name() + "'"));
            projects.put(key, p);
            return p;
        }

        Task task(Project p, String taskName) {
            String key = p.id() + "\u0000" + taskName.trim().toLowerCase(Locale.ROOT);
            Task cached = tasks.get(key);
            if (cached != null) {
                return cached;
            }
            Task t = catalogDao.findTaskByName(p.id(), taskName.trim())
                    .orElseThrow(() -> new ValidationException("Unknown task '" + taskName + "' in project '" + p.name() + "'"));
            tasks.put(key, t);
            return t;
        }
    }

    record ImportEntry(String date, String start, String end, String duration, Integer durationMinutes,
                       String client, String project, String task, String description, Boolean billable) {
        static final String FIELDS = "date, start, end, duration, durationMinutes, client, project, task, description, billable";
    }
}
