package org.crochet.security;

import org.crochet.common.entity.BaseEntity;

public interface PermissionService {
    void checkUserPermission(BaseEntity entity);
    void validateUserLoggedIn();
    boolean isAdmin();
    boolean isOwner(BaseEntity entity);
    boolean canAccess(BaseEntity entity);
}
