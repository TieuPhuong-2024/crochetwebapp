package org.crochet.catalog.pattern;

import org.crochet.common.dto.PaginationResponse;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public interface PatternService {
    void createOrUpdate(PatternRequest request);

    PaginationResponse<PatternResponse> getPatterns(int offset, int limit, String sortBy, String sortDir, String categoryId, Specification<Pattern> spec);

    List<PatternResponse> getLimitedPatterns();

    List<String> getPatternIds(int offset, int limit);

    PatternResponse getDetail(String id);

    Pattern findById(String id);

    void deletePattern(String id);
}
