package org.timetracker.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.timetracker.catalog.CatalogService;
import org.timetracker.catalog.Project;
import org.timetracker.common.ValidationException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Clients, projects and tasks. Everything on one page, that is what admins asked for. */
@Controller
@RequestMapping("/admin/catalog")
public class AdminCatalogController {

    private final CatalogService catalog;

    public AdminCatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public String page(@RequestParam(defaultValue = "false") boolean showInactive, Model model) {
        Map<Long, List<Project>> projectsByClient = catalog.projects().stream()
                .filter(p -> showInactive || p.active())
                .collect(Collectors.groupingBy(Project::clientId));
        model.addAttribute("clients", catalog.clients().stream().filter(c -> showInactive || c.active()).toList());
        model.addAttribute("projectsByClient", projectsByClient);
        model.addAttribute("tasksByProject", catalog.tasksByProject());
        model.addAttribute("showInactive", showInactive);
        return "admin/catalog";
    }

    @PostMapping("/clients")
    public String createClient(@RequestParam String name, RedirectAttributes ra) {
        return run(ra, () -> catalog.createClient(name), "Client created");
    }

    @PostMapping("/clients/{id}")
    public String updateClient(@PathVariable long id, @RequestParam String name,
                               @RequestParam(defaultValue = "false") boolean active, RedirectAttributes ra) {
        return run(ra, () -> catalog.updateClient(id, name, active), "Client saved");
    }

    @PostMapping("/clients/{id}/delete")
    public String deleteClient(@PathVariable long id, RedirectAttributes ra) {
        return run(ra, () -> catalog.deleteClient(id), "Client deleted");
    }

    @PostMapping("/projects")
    public String createProject(@RequestParam long clientId, @RequestParam String name,
                                @RequestParam(required = false) String code,
                                @RequestParam(defaultValue = "false") boolean billableDefault, RedirectAttributes ra) {
        return run(ra, () -> catalog.createProject(clientId, name, code, billableDefault), "Project created");
    }

    @PostMapping("/projects/{id}")
    public String updateProject(@PathVariable long id, @RequestParam String name, @RequestParam(required = false) String code,
                                @RequestParam(defaultValue = "false") boolean billableDefault,
                                @RequestParam(defaultValue = "false") boolean active, RedirectAttributes ra) {
        return run(ra, () -> catalog.updateProject(id, name, code, billableDefault, active), "Project saved");
    }

    @PostMapping("/projects/{id}/delete")
    public String deleteProject(@PathVariable long id, RedirectAttributes ra) {
        return run(ra, () -> catalog.deleteProject(id), "Project deleted");
    }

    @PostMapping("/tasks")
    public String createTask(@RequestParam long projectId, @RequestParam String name, RedirectAttributes ra) {
        return run(ra, () -> catalog.createTask(projectId, name), "Task created");
    }

    @PostMapping("/tasks/{id}")
    public String updateTask(@PathVariable long id, @RequestParam String name,
                             @RequestParam(defaultValue = "false") boolean active, RedirectAttributes ra) {
        return run(ra, () -> catalog.updateTask(id, name, active), "Task saved");
    }

    @PostMapping("/tasks/{id}/delete")
    public String deleteTask(@PathVariable long id, RedirectAttributes ra) {
        return run(ra, () -> catalog.deleteTask(id), "Task deleted");
    }

    private String run(RedirectAttributes ra, Runnable action, String message) {
        try {
            action.run();
            ra.addFlashAttribute("success", message);
        } catch (ValidationException e) {
            ra.addFlashAttribute("errors", e.getErrors());
        }
        return "redirect:/admin/catalog";
    }
}
