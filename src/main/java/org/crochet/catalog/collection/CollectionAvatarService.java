package org.crochet.catalog.collection;

import org.crochet.catalog.freepattern.FreePattern;

public interface CollectionAvatarService {
    void updateAvatar(Collection collection, FreePattern freePattern);
    void updateAvatarFromNextPattern(Collection collection);
}
