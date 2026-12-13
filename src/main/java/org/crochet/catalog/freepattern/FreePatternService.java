package org.crochet.catalog.freepattern;

import lombok.RequiredArgsConstructor;
import org.crochet.common.dto.PaginationResponse;
import org.crochet.user.entity.User;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Thin facade delegating {@link FreePattern} operations to
 * {@link FreePatternCommandService} and {@link FreePatternQueryService}.
 */
@Service
@RequiredArgsConstructor
public class FreePatternService {
    private final FreePatternCommandService commandService;
    private final FreePatternQueryService queryService;

    public void createOrUpdate(FreePatternRequest request) {
        commandService.createOrUpdate(request);
    }

    public PaginationResponse<FreePatternResponse> getAllFreePatterns(
            int offset, int limit, String sortBy, String sortDir,
            String categoryId, Specification<FreePattern> spec) {
        return queryService.getAllFreePatterns(offset, limit, sortBy, sortDir, categoryId, spec);
    }

    public PaginationResponse<FreePatternResponse> getAllByUser(
            int offset, int limit, String sortBy, String sortDir,
            String userId, Specification<FreePattern> spec) {
        return queryService.getAllByUser(offset, limit, sortBy, sortDir, userId, spec);
    }

    public List<FreePatternResponse> getLimitedFreePatterns() {
        return queryService.getLimitedFreePatterns();
    }

    public FreePatternResponse getDetail(String id) {
        return queryService.getDetail(id);
    }

    public void delete(String id) {
        commandService.delete(id);
    }

    public List<String> getFreePatternIds(int offset, int limit) {
        return queryService.getFreePatternIds(offset, limit);
    }

    public void deleteAllById(List<String> ids) {
        commandService.deleteAllById(ids);
    }

    public PaginationResponse<FreePatternResponse> getFreePatternsByCollectionId(
            String userId, String collectionId, int offset, int limit, String sortBy, String sortDir) {
        return queryService.getFreePatternsByCollectionId(userId, collectionId, offset, limit, sortBy, sortDir);
    }

    public FreePattern findById(String id) {
        return queryService.findById(id);
    }

    public boolean existByFreePatternAndUser(String freePatternId, User user) {
        return queryService.existByFreePatternAndUser(freePatternId, user);
    }

    public boolean existLikeByFreePatternAndUser(String freePatternId, User user) {
        return queryService.existLikeByFreePatternAndUser(freePatternId, user);
    }

    public PaginationResponse<FreePatternResponse> getLikedFreePatterns(
            String userId, int offset, int limit, String sortBy, String sortDir) {
        return queryService.getLikedFreePatterns(userId, offset, limit, sortBy, sortDir);
    }
}
