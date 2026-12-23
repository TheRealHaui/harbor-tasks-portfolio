package org.timetracker.time;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.timetracker.catalog.CatalogDao;
import org.timetracker.catalog.Project;
import org.timetracker.catalog.Task;
import org.timetracker.common.Durations;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.db.DuplicateKeyException;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
public class TimeEntryService {

    static final long MAX_ENTRY_SECONDS = 24 * 3600;
    /** Timers shorter than this are thrown away on stop (accidental clicks). */
    static final long MIN_TIMER_SECONDS = 60;
    static final int MAX_DESCRIPTION = 1000;

    private final TimeEntryDao dao;
    private final CatalogDao catalogDao;
    private final Clock clock;

    public TimeEntryService(TimeEntryDao dao, CatalogDao catalogDao, Clock clock) {
        this.dao = dao;
        this.catalogDao = catalogDao;
        this.clock = clock;
    }

    public Optional<TimeEntry> running(long userId) {
        return dao.findRunning(userId);
    }

    public TimeEntry get(long userId, long entryId) {
        TimeEntry e = dao.findById(entryId).orElseThrow(() -> new NotFoundException("Time entry", entryId));
        if (e.userId() != userId) {
            // don't reveal that the entry exists
            throw new NotFoundException("Time entry", entryId);
        }
        return e;
    }

    /** Starts a timer. A timer that is already running is stopped first. */
    @Transactional
    public TimeEntry startTimer(long userId, Long projectId, Long taskId, String description) {
        Project project = bookableProject(projectId);
        Long resolvedTask = checkTask(project, taskId, null);
        String desc = cleanDescription(description);
        LocalDateTime now = now();
        dao.findRunning(userId).ifPresent(r -> stop(r, now));
        try {
            long id = dao.insert(userId, project.id(), resolvedTask, now.toLocalDate(), now, null, null, desc,
                    project.billableDefault(), EntrySource.TIMER, null, now);
            return dao.findById(id).orElseThrow();
        } catch (DuplicateKeyException e) {
            // two parallel start requests (double click) - unique index on running entries kicks in
            throw new ValidationException("A timer is already running");
        }
    }

    /**
     * Stops the running timer.
     *
     * @return the stopped entry; empty if no timer was running or it ran less than a minute and was discarded
     */
    @Transactional
    public Optional<TimeEntry> stopTimer(long userId) {
        Optional<TimeEntry> running = dao.findRunning(userId);
        running.ifPresent(r -> stop(r, now()));
        return running.flatMap(r -> dao.findById(r.id()));
    }

    private void stop(TimeEntry running, LocalDateTime end) {
        long seconds = Math.max(0, Duration.between(running.startTime(), end).getSeconds());
        if (seconds < MIN_TIMER_SECONDS) {
            dao.delete(running.id());
            return;
        }
        dao.stop(running.id(), end, seconds, now());
    }

    @Transactional
    public long createManual(long userId, EntryInput in) {
        Prepared p = prepare(userId, in, null, null);
        return dao.insert(userId, p.projectId, p.taskId, p.workDate, p.start, p.end, p.durationSec, p.description,
                p.billable, EntrySource.MANUAL, null, now());
    }

    /**
     * Used by the JSON import. Validates like a manual entry and inserts with source IMPORT.
     * Must be called inside a transaction (the import runs all entries in one).
     */
    public long createImported(long userId, EntryInput in, long batchId) {
        Prepared p = prepare(userId, in, null, null);
        return dao.insert(userId, p.projectId, p.taskId, p.workDate, p.start, p.end, p.durationSec, p.description,
                p.billable, EntrySource.IMPORT, batchId, now());
    }

    @Transactional
    public void update(long userId, long entryId, EntryInput in) {
        TimeEntry existing = get(userId, entryId);
        if (existing.running()) {
            // only metadata of a running timer can be changed, times are set when it stops
            Project project = Objects.equals(in.projectId(), existing.projectId())
                    ? catalogDao.findProject(existing.projectId()).orElseThrow()
                    : bookableProject(in.projectId());
            Long task = checkTask(project, in.taskId(), existing.taskId());
            boolean billable = in.billable() != null ? in.billable() : existing.billable();
            dao.update(entryId, project.id(), task, existing.workDate(), existing.startTime(), null, null,
                    cleanDescription(in.description()), billable, now());
            return;
        }
        Prepared p = prepare(userId, in, existing, entryId);
        dao.update(entryId, p.projectId, p.taskId, p.workDate, p.start, p.end, p.durationSec, p.description, p.billable, now());
    }

    @Transactional
    public void delete(long userId, long entryId) {
        get(userId, entryId);
        dao.delete(entryId);
    }

    public WeekView week(long userId, LocalDate anyDayInWeek) {
        LocalDate monday = anyDayInWeek.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        List<TimeEntry> entries = dao.findForUser(userId, monday, sunday);
        Map<LocalDate, Long> totals = dao.dailyTotals(userId, monday, sunday);
        return new WeekView(monday, entries, totals, LocalDate.now(clock));
    }

    // -------------------------------------------------------------------------------------

    private Prepared prepare(long userId, EntryInput in, TimeEntry existing, Long excludeId) {
        List<String> errors = new ArrayList<>();
        if (in.workDate() == null) {
            errors.add("Date is required");
        } else if (in.workDate().isAfter(LocalDate.now(clock).plusDays(31))) {
            errors.add("Date is more than a month in the future");
        } else if (in.workDate().isBefore(LocalDate.of(2000, 1, 1))) {
            errors.add("Date is before 2000-01-01");
        }

        Project project = null;
        try {
            // an existing entry may keep its (meanwhile deactivated) project
            if (existing != null && Objects.equals(existing.projectId(), in.projectId())) {
                project = catalogDao.findProject(existing.projectId()).orElseThrow();
            } else {
                project = bookableProject(in.projectId());
            }
        } catch (ValidationException e) {
            errors.addAll(e.getErrors());
        }

        Long taskId = null;
        if (project != null) {
            try {
                taskId = checkTask(project, in.taskId(), existing == null ? null : existing.taskId());
            } catch (ValidationException e) {
                errors.addAll(e.getErrors());
            }
        }

        LocalDateTime start = null;
        LocalDateTime end = null;
        Long duration = null;
        boolean hasTimes = in.start() != null || in.end() != null;
        if (hasTimes) {
            if (in.start() == null || in.end() == null) {
                errors.add("Both start and end time are required (or give a duration instead)");
            } else if (!in.end().isAfter(in.start())) {
                errors.add("End time must be after start time (entries can't span midnight, split them)");
            } else if (in.workDate() != null) {
                start = in.workDate().atTime(in.start());
                end = in.workDate().atTime(in.end());
                duration = Duration.between(start, end).getSeconds();
                if (in.durationSec() != null && !in.durationSec().equals(duration)) {
                    errors.add("Duration does not match start and end time. Give either times or a duration.");
                }
            }
        } else if (in.durationSec() == null) {
            errors.add("Either start and end time or a duration is required");
        } else {
            duration = in.durationSec();
        }
        if (duration != null) {
            if (duration <= 0) {
                errors.add("Duration must be greater than zero");
            } else if (duration > MAX_ENTRY_SECONDS) {
                errors.add("Duration must not exceed 24 hours");
            }
        }

        String description = null;
        try {
            description = cleanDescription(in.description());
        } catch (ValidationException e) {
            errors.addAll(e.getErrors());
        }

        if (errors.isEmpty() && start != null) {
            List<TimeEntry> overlapping = dao.findOverlapping(userId, start, end, excludeId);
            if (!overlapping.isEmpty()) {
                TimeEntry o = overlapping.get(0);
                errors.add("Overlaps with existing entry on " + o.workDate() + " "
                        + o.startTime().toLocalTime() + "-" + o.endTime().toLocalTime() + " (" + o.projectLabel() + ")");
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }

        boolean billable = in.billable() != null ? in.billable() : project.billableDefault();
        return new Prepared(project.id(), taskId, in.workDate(), start, end, duration, description, billable);
    }

    private Project bookableProject(Long projectId) {
        if (projectId == null) {
            throw new ValidationException("Project is required");
        }
        Project p = catalogDao.findProject(projectId).orElseThrow(() -> new ValidationException("Unknown project " + projectId));
        if (!p.bookable()) {
            throw new ValidationException("Project '" + p.label() + "' is inactive");
        }
        return p;
    }

    /** Returns the task id (or null) after checking it belongs to the project. */
    private Long checkTask(Project project, Long taskId, Long previousTaskId) {
        if (taskId == null) {
            return null;
        }
        Task t = catalogDao.findTask(taskId).orElseThrow(() -> new ValidationException("Unknown task " + taskId));
        if (t.projectId() != project.id()) {
            throw new ValidationException("Task '" + t.name() + "' does not belong to project '" + project.name() + "'");
        }
        if (!t.active() && !taskId.equals(previousTaskId)) {
            throw new ValidationException("Task '" + t.name() + "' is inactive");
        }
        return taskId;
    }

    private static String cleanDescription(String d) {
        if (d == null || d.isBlank()) {
            return null;
        }
        String s = d.strip();
        if (s.length() > MAX_DESCRIPTION) {
            throw new ValidationException("Description is too long (max " + MAX_DESCRIPTION + " characters)");
        }
        return s;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    public static String formatSeconds(Long s) {
        return Durations.hm(s);
    }

    private record Prepared(long projectId, Long taskId, LocalDate workDate, LocalDateTime start, LocalDateTime end,
                            Long durationSec, String description, boolean billable) {
    }
}
