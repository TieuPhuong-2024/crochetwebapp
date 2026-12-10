package org.crochet.catalog.freepattern;

import com.turkraft.springfilter.converter.FilterSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.crochet.catalog.collection.CollectionFreePatternRepository;
import org.crochet.common.dto.PaginationResponse;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.enums.TargetType;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.mapper.PaginationMapper;
import org.crochet.content.setting.Setting;
import org.crochet.content.setting.SettingUtil;
import org.crochet.engagement.comment.CommentRepository;
import org.crochet.engagement.interaction.LikeRepository;
import org.crochet.security.SecurityUtils;
import org.crochet.user.entity.User;
import org.crochet.user.service.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Read-side service for {@link FreePattern} queries and user-status projections.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FreePatternQueryService {
    private final FreePatternRepository freePatternRepository;
    private final FreePatternRepositoryCustom freePatternRepositoryCustom;
    private final SettingUtil settingUtil;
    private final UserService userService;
    private final CommentRepository commentRepository;
    private final CollectionFreePatternRepository collectionFreePatternRepository;
    private final LikeRepository likeRepository;

    @Transactional(readOnly = true)
    public PaginationResponse<FreePatternResponse> getAllFreePatterns(
            int offset,
            int limit,
            String sortBy,
            String sortDir,
            String categoryId,
            Specification<FreePattern> spec) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        Pageable pageable = PageRequest.of(offset, limit, sort);
        boolean hasFilter = hasFilterChildren(spec);
        boolean hasCategory = StringUtils.hasText(categoryId);

        long totalElements;
        List<FreePatternResponse> content;

        if (hasCategory) {
            var categorySpec = FreePatternSpecifications.getAllByCategoryId(categoryId);
            spec = Objects.nonNull(spec) ? spec.and(categorySpec) : categorySpec;
            if (hasFilter) {
                List<String> ids = freePatternRepositoryCustom.findAllIds(spec);
                content = freePatternRepository.getFrepByIds(ids, pageable).getContent();
                totalElements = ids.size();
            } else {
                totalElements = freePatternRepository.countByCategoryId(categoryId);
                content = freePatternRepository.findAll(spec, pageable).stream()
                        .map(this::convertToResponse)
                        .toList();
            }
        } else if (hasFilter) {
            List<String> ids = freePatternRepositoryCustom.findAllIds(spec);
            content = freePatternRepository.getFrepByIds(ids, pageable).getContent();
            totalElements = ids.size();
        } else {
            totalElements = freePatternRepository.countAllFreePatterns();
            content = freePatternRepository.getFrepWithPageable(pageable).getContent();
        }

        enrichUserStatus(content);
        return buildPaginationResponse(content, offset, limit, totalElements);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<FreePatternResponse> getAllByUser(
            int offset,
            int limit,
            String sortBy,
            String sortDir,
            String userId,
            Specification<FreePattern> spec) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        Pageable pageable = PageRequest.of(offset, limit, sort);

        long totalElements;
        List<FreePatternResponse> content;

        if (hasFilterChildren(spec)) {
            var freePatternIds = freePatternRepositoryCustom.findAllIds(spec);
            content = freePatternRepository.getByUserAndIds(userId, freePatternIds, pageable).getContent();
            totalElements = freePatternIds.size();
        } else {
            totalElements = freePatternRepository.countByUserId(userId);
            content = freePatternRepository.getByUserWithPageable(userId, pageable).getContent();
        }

        enrichUserStatus(content);
        return buildPaginationResponse(content, offset, limit, totalElements);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public List<FreePatternResponse> getLimitedFreePatterns() {
        var settingsMap = settingUtil.getSettingsMap();
        if (settingsMap.isEmpty()) {
            return Collections.emptyList();
        }
        var direction = settingsMap.getOrDefault(
                "homepage.fp.direction",
                new Setting("homepage.fp.direction", "desc")).getValue();
        var orderBy = settingsMap.getOrDefault(
                "homepage.fp.orderBy",
                new Setting("homepage.fp.orderBy", "createdDate")).getValue();
        var limit = settingsMap.getOrDefault(
                "homepage.fp.limit",
                new Setting("homepage.fp.limit", "12")).getValue();
        Sort sort = Sort.by(Sort.Direction.fromString(direction), orderBy);
        Pageable pageable = PageRequest.of(0, Integer.parseInt(limit), sort);

        List<FreePatternResponse> patterns = freePatternRepository.findLimitedNumFreePattern(pageable);
        enrichUserStatus(patterns);
        return patterns;
    }

    @Transactional(readOnly = true)
    public List<String> getFreePatternIds(int offset, int limit) {
        Pageable pageable = PageRequest.of(offset, limit);
        return freePatternRepository.getFreePatternIds(pageable);
    }

    @Transactional(readOnly = true)
    public FreePatternResponse getDetail(String id) {
        var frep = freePatternRepository.findFrepById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.message(),
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.code()));
        var commentCount = commentRepository.countByFreePatternId(id);

        var isLiked = false;
        var inCollection = false;
        var currentUser = SecurityUtils.getCurrentUser();
        if (Objects.nonNull(currentUser)) {
            isLiked = likeRepository.existsByUserIdAndTargetIdAndTargetType(currentUser.getId(), id,
                    TargetType.FREE_PATTERN);
            inCollection = collectionFreePatternRepository.existsByFreePatternAndUserOptimized(id, currentUser.getId());
        }

        var response = convertToResponse(frep);
        response.setCommentCount(commentCount);
        response.setIsLiked(isLiked);
        response.setInCollection(inCollection);
        return response;
    }

    @Transactional(readOnly = true)
    public PaginationResponse<FreePatternResponse> getFreePatternsByCollectionId(
            String userId,
            String collectionId,
            int offset,
            int limit,
            String sortBy,
            String sortDir) {
        Pageable pageable = PageRequest.of(offset, limit, Sort.Direction.fromString(sortDir), sortBy);
        var frepResponse = freePatternRepository.getFrepsByCollection(userId, collectionId, pageable);
        enrichUserStatus(frepResponse.getContent());
        return PaginationMapper.toPagination(frepResponse);
    }

    @Transactional(readOnly = true)
    public FreePattern findById(String id) {
        return freePatternRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.message(),
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.code()));
    }

    @Transactional(readOnly = true)
    public boolean existByFreePatternAndUser(String freePatternId, User user) {
        if (Objects.isNull(user)) {
            return false;
        }
        return collectionFreePatternRepository.existsByFreePatternAndUserOptimized(freePatternId, user.getId());
    }

    @Transactional(readOnly = true)
    public boolean existLikeByFreePatternAndUser(String freePatternId, User user) {
        if (Objects.isNull(user)) {
            return false;
        }
        return likeRepository.existsByUserIdAndTargetIdAndTargetType(
                user.getId(), freePatternId, TargetType.FREE_PATTERN);
    }

    @Transactional(readOnly = true)
    public PaginationResponse<FreePatternResponse> getLikedFreePatterns(
            String userId,
            int offset,
            int limit,
            String sortBy,
            String sortDir) {
        Pageable pageable = PageRequest.of(offset, limit, Sort.Direction.fromString(sortDir), sortBy);
        long totalElements = freePatternRepository.countLikedFreePatterns(userId);
        List<FreePatternResponse> content = freePatternRepository.getLikedFreePatterns(userId, pageable);

        enrichUserStatus(content);
        return buildPaginationResponse(content, offset, limit, totalElements);
    }

    @SuppressWarnings("ConstantValue")
    private boolean hasFilterChildren(Specification<FreePattern> spec) {
        if (!(spec instanceof FilterSpecification<FreePattern> filterSpec)) {
            return false;
        }
        var filter = filterSpec.getFilter();
        return Objects.nonNull(filter) && !CollectionUtils.isEmpty(filter.getChildren());
    }

    private void enrichUserStatus(List<FreePatternResponse> patterns) {
        if (CollectionUtils.isEmpty(patterns)) {
            return;
        }
        var currentUser = SecurityUtils.getCurrentUser();
        if (Objects.isNull(currentUser)) {
            resetUserStatus(patterns);
            return;
        }
        try {
            var patternIds = patterns.stream()
                    .map(FreePatternResponse::getId)
                    .collect(Collectors.toSet());

            List<Object[]> collectionResults = collectionFreePatternRepository
                    .existFreePatternsInCollection(patternIds, currentUser.getId());
            Map<String, Boolean> collectionStatus = collectionResults.stream()
                    .collect(Collectors.toMap(
                            result -> (String) result[0],
                            result -> (Boolean) result[1]
                    ));
            List<String> likedIds = likeRepository.findLikedTargetIds(
                    currentUser.getId(), TargetType.FREE_PATTERN, patternIds);
            var likedIdSet = CollectionUtils.isEmpty(likedIds)
                    ? Collections.<String>emptySet()
                    : new HashSet<>(likedIds);

            patterns.forEach(pattern -> {
                pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false));
                pattern.setIsLiked(likedIdSet.contains(pattern.getId()));
            });
        } catch (Exception e) {
            log.warn("Failed to retrieve collection/liked status for user {}: {}",
                    currentUser.getId(), e.getMessage());
            resetUserStatus(patterns);
        }
    }

    private void resetUserStatus(List<FreePatternResponse> patterns) {
        patterns.forEach(pattern -> {
            pattern.setInCollection(false);
            pattern.setIsLiked(false);
        });
    }

    private PaginationResponse<FreePatternResponse> buildPaginationResponse(
            List<FreePatternResponse> content,
            int offset,
            int limit,
            long totalElements) {
        int totalPages = (int) Math.ceil((double) totalElements / limit);
        boolean isLast = offset >= totalPages - 1;

        return PaginationResponse.<FreePatternResponse>builder()
                .contents(content)
                .pageNo(offset)
                .pageSize(limit)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .last(isLast)
                .build();
    }

    private FreePatternResponse convertToResponse(FreePattern freePattern) {
        var user = userService.getById(freePattern.getCreatedBy());
        var response = FreePatternMapper.INSTANCE.toResponse(freePattern);
        if (Objects.nonNull(user)) {
            response.setUserId(user.getId());
            response.setUsername(user.getName());
            response.setUserAvatar(user.getImageUrl());
        }
        return response;
    }
}
