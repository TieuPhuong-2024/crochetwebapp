package org.crochet.catalog.freepattern;

import org.springframework.data.jpa.domain.Specification;

import java.util.List;

public interface FreePatternRepositoryCustom {
    List<String> findAllIds(Specification<FreePattern> spec);
}
