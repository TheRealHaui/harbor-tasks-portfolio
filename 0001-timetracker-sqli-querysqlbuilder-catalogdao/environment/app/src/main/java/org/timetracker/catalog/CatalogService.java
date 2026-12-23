package org.timetracker.catalog;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.db.DuplicateKeyException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CatalogService {

    private final CatalogDao dao;
    private final Clock clock;

    public CatalogService(CatalogDao dao, Clock clock) {
        this.dao = dao;
        this.clock = clock;
    }

    public List<Client> clients() {
        return dao.findClients();
    }

    public List<Project> projects() {
        return dao.findProjects();
    }

    public List<Project> bookableProjects() {
        return dao.findProjects().stream().filter(Project::bookable).toList();
    }

    public List<Task> tasks() {
        return dao.findTasks();
    }

    public Map<Long, List<Task>> tasksByProject() {
        return dao.findTasks().stream().collect(Collectors.groupingBy(Task::projectId));
    }

    public Client client(long id) {
        return dao.findClient(id).orElseThrow(() -> new NotFoundException("Client", id));
    }

    public Project project(long id) {
        return dao.findProject(id).orElseThrow(() -> new NotFoundException("Project", id));
    }

    public Task task(long id) {
        return dao.findTask(id).orElseThrow(() -> new NotFoundException("Task", id));
    }

    @Transactional
    public long createClient(String name) {
        String n = required(name, "Client name");
        try {
            return dao.insertClient(n, now());
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Client '" + n + "' already exists");
        }
    }

    @Transactional
    public void updateClient(long id, String name, boolean active) {
        client(id);
        String n = required(name, "Client name");
        try {
            dao.updateClient(id, n, active);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Client '" + n + "' already exists");
        }
    }

    @Transactional
    public void deleteClient(long id) {
        client(id);
        if (dao.countProjectsOfClient(id) > 0) {
            throw new ValidationException("Client still has projects. Delete them first or deactivate the client.");
        }
        dao.deleteClient(id);
    }

    @Transactional
    public long createProject(long clientId, String name, String code, boolean billableDefault) {
        client(clientId);
        String n = required(name, "Project name");
        try {
            return dao.insertProject(clientId, n, blankToNull(code), billableDefault, now());
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Project '" + n + "' already exists for this client");
        }
    }

    @Transactional
    public void updateProject(long id, String name, String code, boolean billableDefault, boolean active) {
        project(id);
        String n = required(name, "Project name");
        try {
            dao.updateProject(id, n, blankToNull(code), billableDefault, active);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Project '" + n + "' already exists for this client");
        }
    }

    @Transactional
    public void deleteProject(long id) {
        project(id);
        if (dao.countEntriesForProject(id) > 0) {
            throw new ValidationException("Project has time entries and cannot be deleted. Deactivate it instead.");
        }
        dao.deleteProject(id);
    }

    @Transactional
    public long createTask(long projectId, String name) {
        project(projectId);
        String n = required(name, "Task name");
        try {
            return dao.insertTask(projectId, n, now());
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Task '" + n + "' already exists in this project");
        }
    }

    @Transactional
    public void updateTask(long id, String name, boolean active) {
        task(id);
        String n = required(name, "Task name");
        try {
            dao.updateTask(id, n, active);
        } catch (DuplicateKeyException e) {
            throw new ValidationException("Task '" + n + "' already exists in this project");
        }
    }

    @Transactional
    public void deleteTask(long id) {
        task(id);
        if (dao.countEntriesForTask(id) > 0) {
            throw new ValidationException("Task has time entries and cannot be deleted. Deactivate it instead.");
        }
        dao.deleteTask(id);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(field + " is required");
        }
        if (value.trim().length() > 200) {
            throw new ValidationException(field + " is too long (max 200)");
        }
        return value.trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
