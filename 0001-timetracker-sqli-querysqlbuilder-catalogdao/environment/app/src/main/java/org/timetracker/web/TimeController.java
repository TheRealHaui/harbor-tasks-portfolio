package org.timetracker.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.timetracker.catalog.CatalogService;
import org.timetracker.catalog.Project;
import org.timetracker.catalog.Task;
import org.timetracker.common.Durations;
import org.timetracker.common.ValidationException;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.time.EntryInput;
import org.timetracker.time.TimeEntry;
import org.timetracker.time.TimeEntryService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class TimeController {

    private final TimeEntryService timeEntryService;
    private final CatalogService catalogService;
    private final Clock clock;

    public TimeController(TimeEntryService timeEntryService, CatalogService catalogService, Clock clock) {
        this.timeEntryService = timeEntryService;
        this.catalogService = catalogService;
        this.clock = clock;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/time";
    }

    @GetMapping("/time")
    public String week(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(required = false) String date, Model model) {
        LocalDate day;
        try {
            day = date == null ? LocalDate.now(clock) : LocalDate.parse(date);
        } catch (RuntimeException e) {
            day = LocalDate.now(clock);
        }
        model.addAttribute("week", timeEntryService.week(me.getId(), day));
        model.addAttribute("running", timeEntryService.running(me.getId()).orElse(null));
        model.addAttribute("today", LocalDate.now(clock));
        if (!model.containsAttribute("form")) {
            Map<String, String> form = new HashMap<>();
            form.put("workDate", (day.equals(LocalDate.now(clock)) || date == null ? LocalDate.now(clock) : day).toString());
            model.addAttribute("form", form);
        }
        addCatalog(model);
        return "time/week";
    }

    @PostMapping("/time/timer/start")
    public String start(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(required = false) String projectId,
                        @RequestParam(required = false) String taskId, @RequestParam(required = false) String description,
                        RedirectAttributes ra) {
        try {
            timeEntryService.startTimer(me.getId(), FormUtil.id(projectId), FormUtil.id(taskId), description);
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
        }
        return "redirect:/time";
    }

    @PostMapping("/time/timer/stop")
    public String stop(@AuthenticationPrincipal AppUserPrincipal me, RedirectAttributes ra) {
        timeEntryService.stopTimer(me.getId()).ifPresentOrElse(
                e -> ra.addFlashAttribute("success", "Timer stopped: " + e.durationLabel() + " on " + e.projectLabel()),
                () -> ra.addFlashAttribute("success", "Timer stopped. It ran less than a minute and was discarded."));
        return "redirect:/time";
    }

    @PostMapping("/time/entries")
    public String create(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam Map<String, String> form, RedirectAttributes ra) {
        LocalDate date = null;
        try {
            EntryInput in = toInput(form);
            date = in.workDate();
            timeEntryService.createManual(me.getId(), in);
            ra.addFlashAttribute("success", "Entry saved");
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
            Map<String, String> copy = new HashMap<>(form);
            copy.remove("_csrf");
            ra.addFlashAttribute("form", copy);
        }
        return "redirect:/time" + (date == null ? "" : "?date=" + date);
    }

    @GetMapping("/time/entries/{id}/edit")
    public String edit(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id, Model model) {
        TimeEntry e = timeEntryService.get(me.getId(), id);
        model.addAttribute("entry", e);
        if (!model.containsAttribute("form")) {
            Map<String, String> form = new HashMap<>();
            form.put("projectId", String.valueOf(e.projectId()));
            form.put("taskId", e.taskId() == null ? "" : e.taskId().toString());
            form.put("workDate", e.workDate().toString());
            form.put("start", e.startTime() == null ? "" : e.startTime().toLocalTime().toString());
            form.put("end", e.endTime() == null ? "" : e.endTime().toLocalTime().toString());
            form.put("duration", e.startTime() == null && e.durationSec() != null ? Durations.hm(e.durationSec()) : "");
            form.put("description", e.description() == null ? "" : e.description());
            form.put("billable", String.valueOf(e.billable()));
            model.addAttribute("form", form);
        }
        addCatalog(model);
        // make sure the entry's own (possibly inactive) project stays selectable
        @SuppressWarnings("unchecked")
        List<Project> projects = (List<Project>) model.getAttribute("projects");
        if (projects.stream().noneMatch(p -> p.id() == e.projectId())) {
            model.addAttribute("projects", java.util.stream.Stream.concat(projects.stream(),
                    java.util.stream.Stream.of(catalogService.project(e.projectId()))).toList());
        }
        @SuppressWarnings("unchecked")
        List<Task> tasks = (List<Task>) model.getAttribute("tasks");
        if (e.taskId() != null && tasks.stream().noneMatch(t -> t.id() == e.taskId())) {
            model.addAttribute("tasks", java.util.stream.Stream.concat(tasks.stream(),
                    java.util.stream.Stream.of(catalogService.task(e.taskId()))).toList());
        }
        return "time/edit";
    }

    @PostMapping("/time/entries/{id}")
    public String update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id,
                         @RequestParam Map<String, String> form, RedirectAttributes ra) {
        try {
            EntryInput in = toInput(form);
            timeEntryService.update(me.getId(), id, in);
            ra.addFlashAttribute("success", "Entry updated");
            return "redirect:/time?date=" + (in.workDate() == null ? LocalDate.now(clock) : in.workDate());
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
            Map<String, String> copy = new HashMap<>(form);
            copy.remove("_csrf");
            ra.addFlashAttribute("form", copy);
            return "redirect:/time/entries/" + id + "/edit";
        }
    }

    @PostMapping("/time/entries/{id}/delete")
    public String delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id, RedirectAttributes ra) {
        TimeEntry e = timeEntryService.get(me.getId(), id);
        timeEntryService.delete(me.getId(), id);
        ra.addFlashAttribute("success", "Entry deleted");
        return "redirect:/time?date=" + e.workDate();
    }

    private EntryInput toInput(Map<String, String> f) {
        return new EntryInput(
                FormUtil.id(f.get("projectId")),
                FormUtil.id(f.get("taskId")),
                FormUtil.date(f.get("workDate"), "Date"),
                FormUtil.time(f.get("start"), "Start"),
                FormUtil.time(f.get("end"), "End"),
                Durations.parseToSeconds(f.get("duration")),
                f.get("description"),
                FormUtil.triState(f.get("billable")));
    }

    private void addCatalog(Model model) {
        model.addAttribute("projects", catalogService.bookableProjects());
        List<Task> tasks = catalogService.tasks().stream().filter(Task::active).toList();
        model.addAttribute("tasks", tasks);
    }
}
