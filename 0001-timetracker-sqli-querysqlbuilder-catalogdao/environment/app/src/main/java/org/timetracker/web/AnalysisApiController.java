package org.timetracker.web;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.timetracker.analysis.AnalysisService;
import org.timetracker.analysis.QueryDefinition;
import org.timetracker.analysis.QueryResult;
import org.timetracker.analysis.SavedQuery;
import org.timetracker.analysis.SavedQueryService;
import org.timetracker.security.AppUserPrincipal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JSON endpoints used by the analysis page. */
@RestController
@RequestMapping("/api/analysis")
public class AnalysisApiController {

    private final AnalysisService analysisService;
    private final SavedQueryService savedQueryService;

    public AnalysisApiController(AnalysisService analysisService, SavedQueryService savedQueryService) {
        this.analysisService = analysisService;
        this.savedQueryService = savedQueryService;
    }

    @GetMapping("/metadata")
    public Map<String, Object> metadata() {
        return analysisService.metadata();
    }

    @PostMapping("/preview")
    public QueryResult preview(@RequestBody QueryDefinition definition) {
        return analysisService.preview(definition);
    }

    @GetMapping("/saved")
    public List<Map<String, Object>> saved(@AuthenticationPrincipal AppUserPrincipal me) {
        return savedQueryService.visibleTo(me.getId(), me.isAdmin()).stream().map(q -> summary(q, me)).toList();
    }

    @GetMapping("/saved/{id}")
    public Map<String, Object> get(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id) {
        SavedQuery q = savedQueryService.get(id, me.getId(), me.isAdmin());
        Map<String, Object> m = summary(q, me);
        m.put("definition", savedQueryService.definition(q));
        return m;
    }

    @PostMapping("/saved")
    public Map<String, Object> save(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody SaveRequest req) {
        long id = savedQueryService.save(req.id(), me.getId(), me.isAdmin(), req.name(), req.description(),
                Boolean.TRUE.equals(req.shared()), req.definition());
        return summary(savedQueryService.get(id, me.getId(), me.isAdmin()), me);
    }

    @DeleteMapping("/saved/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable long id) {
        savedQueryService.delete(id, me.getId(), me.isAdmin());
        return ResponseEntity.noContent().build();
    }

    private static Map<String, Object> summary(SavedQuery q, AppUserPrincipal me) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.id());
        m.put("name", q.name());
        m.put("description", q.description());
        m.put("shared", q.shared());
        m.put("owner", q.ownerName());
        m.put("mine", q.ownerId() == me.getId());
        m.put("canEdit", q.ownerId() == me.getId() || me.isAdmin());
        m.put("updatedAt", q.updatedAt());
        m.put("lastRunAt", q.lastRunAt());
        return m;
    }

    public record SaveRequest(Long id, String name, String description, Boolean shared, QueryDefinition definition) {
    }
}
