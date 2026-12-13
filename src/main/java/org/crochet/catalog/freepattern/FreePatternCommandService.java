package org.crochet.catalog.freepattern;

import lombok.RequiredArgsConstructor;
import org.crochet.catalog.category.CategoryService;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.security.PermissionService;
import org.crochet.security.SecurityUtils;
import org.crochet.user.enums.RoleType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;

/**
 * Write-side service for {@link FreePattern} domain mutations.
 */
@Service
@RequiredArgsConstructor
public class FreePatternCommandService {
    private final FreePatternRepository freePatternRepository;
    private final PermissionService permissionService;
    private final CategoryService categoryService;
    private final UploadLifecycleService uploads;

    /**
     * Creates a new FreePattern or updates an existing one based on the provided
     * {@link FreePatternRequest}.
     *
     * @param request The {@link FreePatternRequest} containing information for
     *                creating or updating the FreePattern.
     */
    @Transactional
    public void createOrUpdate(FreePatternRequest request) {
        FreePattern freePattern;
        if (!StringUtils.hasText(request.getId())) {
            var category = categoryService.findById(request.getCategoryId());
            freePattern = FreePatternMapper.INSTANCE.toEntity(request);
            freePattern.setCategory(category);
        } else {
            freePattern = findEntityOrThrow(request.getId());
            permissionService.checkUserPermission(freePattern);
            if (StringUtils.hasText(request.getCategoryId())) {
                freePattern.setCategory(categoryService.findById(request.getCategoryId()));
            }
            FreePatternMapper.INSTANCE.update(request, freePattern);
        }
        uploads.attach(new UploadLifecycleService.References()
                .files(freePattern.getImages())
                .files(freePattern.getFiles())
                .content(freePattern.getContent(), freePattern.getDescription()));
        freePatternRepository.save(freePattern);
    }

    /**
     * Deletes a FreePattern identified by the given ID.
     *
     * @param id The unique identifier of the FreePattern to delete.
     */
    @Transactional
    public void delete(String id) {
        var freePattern = findEntityOrThrow(id);
        permissionService.checkUserPermission(freePattern);
        freePatternRepository.delete(freePattern);
    }

    /**
     * Deletes multiple FreePatterns identified by the given IDs.
     *
     * @param ids The list of unique identifiers of the FreePatterns to delete.
     */
    @Transactional
    public void deleteAllById(List<String> ids) {
        var currentUser = SecurityUtils.getCurrentUser();
        if (Objects.isNull(currentUser)) {
            throw new UnauthorizedException(
                    ResultCode.MSG_USER_LOGIN_REQUIRED.message(),
                    ResultCode.MSG_USER_LOGIN_REQUIRED.code());
        }

        // Delete all free patterns if user is admin. Otherwise, delete only free
        // patterns created by the user
        if (currentUser.getRole() == RoleType.ADMIN) {
            freePatternRepository.deleteAllById(ids);
        } else {
            freePatternRepository.deleteAllByIdAndCreatedBy(ids, currentUser.getId());
        }
    }

    private FreePattern findEntityOrThrow(String id) {
        return freePatternRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.message(),
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.code()));
    }
}
