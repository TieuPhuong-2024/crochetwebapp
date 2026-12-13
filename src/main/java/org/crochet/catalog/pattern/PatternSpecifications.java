package org.crochet.catalog.pattern;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.crochet.catalog.category.Category;
import org.springframework.data.jpa.domain.Specification;

@SuppressWarnings("DataFlowIssue")
public class PatternSpecifications {

    public static Specification<Pattern> fetchJoin() {
        return (r, q, cb) -> {
            if (Long.class != q.getResultType()) {
                r.fetch("files", JoinType.LEFT);
                r.fetch("images", JoinType.LEFT);
            }
            q.distinct(true);
            return cb.conjunction();
        };
    }

    public static Specification<Pattern> inHierarchy(String categoryId) {
        return (r, q, cb) -> {
            Subquery<String> subquery = q.subquery(String.class);
            Root<Category> subRoot = subquery.from(Category.class);

            Predicate or = cb.or(cb.equal(subRoot.get("id"), categoryId),
                    cb.equal(subRoot.get("parent").get("id"), categoryId));
            subquery.select(subRoot.get("id"))
                    .where(or);

            q.distinct(true);

            return cb.in(r.get("category").get("id")).value(subquery);
        };
    }
}
