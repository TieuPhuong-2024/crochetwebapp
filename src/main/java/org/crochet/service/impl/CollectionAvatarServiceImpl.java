package org.crochet.service.impl;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.crochet.model.Collection;
import org.crochet.model.FreePattern;
import org.crochet.repository.CollectionFreePatternRepository;
import org.crochet.repository.CollectionRepository;
import org.crochet.service.CollectionAvatarService;
import org.crochet.service.UploadLifecycleService;
import org.springframework.stereotype.Service;

@Service
@Transactional
@RequiredArgsConstructor
public class CollectionAvatarServiceImpl implements CollectionAvatarService {

    private final CollectionRepository collectionRepository;
    private final CollectionFreePatternRepository collectionFreePatternRepository;
    private final UploadLifecycleService uploads;

    @Override
    public void updateAvatar(Collection collection, FreePattern freePattern) {
        if (!freePattern.getImages().isEmpty()) {
            var firstImage = freePattern.getImages()
                    .stream()
                    .findFirst()
                    .get()
                    .getFileContent();
            uploads.attach(new UploadLifecycleService.References().urls(firstImage));
            collection.setAvatar(firstImage);
            collectionRepository.save(collection);
        }
    }

    @Override
    public void updateAvatarFromNextPattern(Collection collection) {
        var avatarUrl = collectionFreePatternRepository.findFirstAvatarUrlByCollectionId(collection.getId());
        uploads.attach(new UploadLifecycleService.References().urls(avatarUrl.orElse(null)));
        collection.setAvatar(avatarUrl.orElse(null));
        collectionRepository.save(collection);
    }
}
