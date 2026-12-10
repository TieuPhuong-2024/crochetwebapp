package org.crochet.repository;

import org.crochet.model.FreePattern;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public interface FreePatternRepositoryCustom {
    List<String> findAllIds(Specification<FreePattern> spec);
}
