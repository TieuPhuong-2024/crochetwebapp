package org.crochet.catalog.freepattern;

import org.crochet.user.entity.User;
import org.crochet.common.dto.PaginationResponse;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public interface FreePatternService {
    void createOrUpdate(FreePatternRequest request);

    PaginationResponse<FreePatternResponse>
    getAllFreePatterns(int offset,
                       int limit,
                       String sortBy,
                       String sortDir,
                       String categoryId,
                       Specification<FreePattern> spec);

    PaginationResponse<FreePatternResponse>
    getAllByUser(int offset,
                 int limit,
                 String sortBy,
                 String sortDir,
                 String userId,
                 Specification<FreePattern> spec);

    List<FreePatternResponse> getLimitedFreePatterns();

    FreePatternResponse getDetail(String id);

    void delete(String id);

    List<String> getFreePatternIds(int offset, int limit);

    void deleteAllById(List<String> ids);

    PaginationResponse<FreePatternResponse>
    getFreePatternsByCollectionId(
            String userId,
            String collectionId,
            int offset,
            int limit,
            String sortBy,
            String sortDir);

    FreePattern findById(String id);

    boolean existByFreePatternAndUser(String freePatternId, User user);

    boolean existLikeByFreePatternAndUser(String freePatternId, User user);

    PaginationResponse<FreePatternResponse>
    getLikedFreePatterns(String userId,
                         int offset,
                         int limit,
                         String sortBy,
                         String sortDir);
}
