package org.crochet.blog.repository;

import jakarta.persistence.criteria.JoinType;
import org.crochet.blog.entity.BlogPost;
import org.springframework.data.jpa.domain.Specification;

@SuppressWarnings("DataFlowIssue")
public class BlogPostSpecifications {

    public static Specification<BlogPost> fetchJoin() {
        return (r, q, cb) -> {
            if (Long.class != q.getResultType()) {
                r.fetch("files", JoinType.LEFT);
            }
            q.distinct(true);
            return cb.conjunction();
        };
    }
}
