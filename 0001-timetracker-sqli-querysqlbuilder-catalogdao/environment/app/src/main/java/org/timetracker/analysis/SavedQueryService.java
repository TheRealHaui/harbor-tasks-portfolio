package org.timetracker.analysis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.timetracker.common.NotFoundException;
import org.timetracker.common.ValidationException;
import org.timetracker.db.DuplicateKeyException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Saved analysis queries ("saved exports"). Owners can edit/delete their own,
 * admins can edit/delete everything. Shared queries are visible to all admins/exporters.
 */
@Service
public class SavedQueryService {

    private final SavedQueryDao dao;
    private final AnalysisService analysisService;
    private final ObjectMapper mapper;
    private final Clock clock;

    public SavedQueryService(SavedQueryDao dao, AnalysisService analysisService, ObjectMapper mapper, Clock clock) {
        this.dao = dao;
        this.analysisService = analysisService;
        this.mapper = mapper;
        this.clock = clock;
    }

    public List<SavedQuery> visibleTo(long userId, boolean admin) {
        return admin ? dao.findAll() : dao.findVisibleTo(userId);
    }

    public SavedQuery get(long id, long userId, boolean admin) {
        SavedQuery q = dao.findById(id).orElseThrow(() -> new NotFoundException("Saved query", id));
        if (!admin && !q.shared() && q.ownerId() != userId) {
            throw new NotFoundException("Saved query", id);
        }
        return q;
    }

    public QueryDefinition definition(SavedQuery q) {
        try {
            return mapper.readValue(q.definitionJson(), QueryDefinition.class);
        } catch (JsonProcessingException e) {
            throw new ValidationException("Saved query '" + q.name() + "' can no longer be read: " + e.getOriginalMessage());
        }
    }

    /**
     * Creates a new saved query, or updates the one with the given id.
     *
     * @return id of the saved query
     */
    @Transactional
    public long save(Long id, long userId, boolean admin, String name, String description, boolean shared, QueryDefinition def) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("Name is required");
        }
        if (name.trim().length() > 120) {
            throw new ValidationException("Name is too long (max 120)");
        }
        analysisService.validate(def);
        String json;
        try {
            json = mapper.writeValueAsString(def.normalized());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String desc = description == null || description.isBlank() ? null : description.trim();
        try {
            if (id == null) {
                return dao.insert(userId, name.trim(), desc, shared, json, now);
            }
            SavedQuery existing = get(id, userId, admin);
            checkCanModify(existing, userId, admin);
            dao.update(id, name.trim(), desc, shared, json, now);
            return id;
        } catch (DuplicateKeyException e) {
            throw new ValidationException("You already have a saved query named '" + name.trim() + "'");
        }
    }

    @Transactional
    public void delete(long id, long userId, boolean admin) {
        SavedQuery q = get(id, userId, admin);
        checkCanModify(q, userId, admin);
        dao.delete(id);
    }

    public void markRun(long id) {
        dao.markRun(id, LocalDateTime.now(clock));
    }

    private static void checkCanModify(SavedQuery q, long userId, boolean admin) {
        if (!admin && q.ownerId() != userId) {
            throw new AccessDeniedException("Only the owner or an administrator can change this query");
        }
    }
}
