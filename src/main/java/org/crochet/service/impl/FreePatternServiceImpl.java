package org.crochet.service.impl;

import com.turkraft.springfilter.converter.FilterSpecification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.crochet.enums.ResultCode;
import org.crochet.enums.RoleType;
import org.crochet.exception.ResourceNotFoundException;
import org.crochet.exception.UnauthorizedException;
import org.crochet.mapper.FreePatternMapper;
import org.crochet.mapper.PaginationMapper;
import org.crochet.model.FreePattern;
import org.crochet.model.Setting;
import org.crochet.model.User;
import org.crochet.payload.request.FreePatternRequest;
import org.crochet.payload.response.FreePatternResponse;
import org.crochet.payload.response.PaginationResponse;
import org.crochet.repository.CollectionFreePatternRepository;
import org.crochet.repository.CommentRepository;
import org.crochet.repository.FreePatternRepositoryCustom;
import org.crochet.repository.FreePatternRepository;
import org.crochet.repository.FreePatternSpecifications;
import org.crochet.repository.LikeRepository;
import org.crochet.enums.TargetType;
import org.crochet.service.CategoryService;
import org.crochet.service.FreePatternService;
import org.crochet.service.PermissionService;
import org.crochet.service.UserService;
import org.crochet.service.UploadLifecycleService;
import org.crochet.util.ObjectUtils;
import org.crochet.util.SecurityUtils;
import org.crochet.util.SettingUtil;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * FreePatternServiceImpl class
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FreePatternServiceImpl implements FreePatternService {
    private final FreePatternRepository freePatternRepository;
    private final SettingUtil settingUtil;
    private final FreePatternRepositoryCustom freePatternRepositoryCustom;
    private final PermissionService permissionService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final CommentRepository commentRepository;
    private final CollectionFreePatternRepository collectionFreePatternRepository;
    private final LikeRepository likeRepository;
    private final UploadLifecycleService uploads;

    /**
     * Creates a new FreePattern or updates an existing one based on the provided
     * {@link FreePatternRequest}.
     * If the request contains an ID, it updates the existing FreePattern with the
     * corresponding ID.
     * If the request does not contain an ID, it creates a new FreePattern.
     *
     * @param request The {@link FreePatternRequest} containing information for
     *                creating or updating the FreePattern.
     */
    @Transactional
    @Override
    public void createOrUpdate(FreePatternRequest request) {
        FreePattern freePattern;
        if (!ObjectUtils.hasText(request.getId())) {
            var category = categoryService.findById(request.getCategoryId());
            freePattern = FreePatternMapper.INSTANCE.toEntity(request);
            freePattern.setCategory(category);
        } else {
            freePattern = findById(request.getId());
            permissionService.checkUserPermission(freePattern);
            FreePatternMapper.INSTANCE.update(request, freePattern);
        }
        uploads.attach(new UploadLifecycleService.References()
                .files(freePattern.getImages())
                .files(freePattern.getFiles())
                .content(freePattern.getContent(), freePattern.getDescription()));
        freePatternRepository.save(freePattern);
    }

    /**
     * Get all free patterns with filter
     *
     * @param offset     Page number
     * @param limit      Page size
     * @param sortBy     Sort by
     * @param sortDir    Sort direction
     * @param categoryId Category id
     * @param spec       Specification<FreePattern>
     * @return PaginatedFreePatternResponse
     */
    @SuppressWarnings("ConstantValue")
    @Transactional(readOnly = true)
    @Override
    public PaginationResponse<FreePatternResponse> getAllFreePatterns(
            int offset,
            int limit,
            String sortBy,
            String sortDir,
            String categoryId,
            Specification<FreePattern> spec) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        Pageable pageable = PageRequest.of(offset, limit, sort);
        var filter = ((FilterSpecification<FreePattern>) spec).getFilter();
        var hasCategory = categoryId != null && !categoryId.isBlank();

        // Tối ưu hóa: Sử dụng truy vấn COUNT riêng biệt thay vì dựa vào Page
        long totalElements;
        List<FreePatternResponse> content;

        if (hasCategory) {
            spec = spec.and(FreePatternSpecifications.getAllByCategoryId(categoryId));
            // Sử dụng COUNT riêng biệt cho category với filter
            if (filter != null && ObjectUtils.isNotEmpty(filter.getChildren())) {
                List<String> ids = freePatternRepositoryCustom.findAllIds(spec);
                content = freePatternRepository.getFrepByIds(ids, pageable).getContent();
                totalElements = ids.size();
            } else {
                totalElements = freePatternRepository.countByCategoryId(categoryId);
                // Sử dụng specification để filter data thay vì getFrepWithPageable
                content = freePatternRepository.findAll(spec, pageable).stream()
                        .map(this::convertToResponse)
                        .toList();
            }
        } else if (filter != null && ObjectUtils.isNotEmpty(filter.getChildren())) {
            List<String> ids = freePatternRepositoryCustom.findAllIds(spec);
            content = freePatternRepository.getFrepByIds(ids, pageable).getContent();
            totalElements = ids.size();
        } else {
            // Sử dụng COUNT riêng biệt cho trường hợp không có filter
            totalElements = freePatternRepository.countAllFreePatterns();
            content = freePatternRepository.getFrepWithPageable(pageable).getContent();
        }

        // Thêm collection status cho từng pattern (chỉ khi user đã login)
        if (!content.isEmpty()) {
            // Kiểm tra xem user có login không
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var patternIds = content.stream()
                            .map(FreePatternResponse::getId)
                            .collect(Collectors.toSet());

                    List<Object[]> collectionResults = collectionFreePatternRepository.existFreePatternsInCollection(patternIds,
                            currentUser.getId());
                    Map<String, Boolean> collectionStatus = collectionResults.stream()
                            .collect(Collectors.toMap(
                                    result -> (String) result[0], // fp.id
                                    result -> (Boolean) result[1] // CASE WHEN EXISTS...
                            ));
                    content.forEach(
                            pattern -> pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false)));

                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.FREE_PATTERN, patternIds);
                    content.forEach(pattern -> pattern.setIsLiked(likedIds.contains(pattern.getId())));
                } catch (Exception e) {
                    log.warn("Failed to retrieve collection/liked status for user {}: {}", currentUser.getId(), e.getMessage());
                    // Nếu có lỗi, set tất cả patterns là false
                    content.forEach(pattern -> {
                        pattern.setInCollection(false);
                        pattern.setIsLiked(false);
                    });
                }
            } else {
                // Nếu user chưa login, set tất cả patterns là false
                content.forEach(pattern -> {
                    pattern.setInCollection(false);
                    pattern.setIsLiked(false);
                });
            }
        }

        // Tính toán thông tin phân trang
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

    /**
     * Retrieves a paginated and sorted list of free patterns associated with a
     * specific user,
     * optionally filtered by specified criteria.
     *
     * @param offset  the page number to retrieve (zero-based)
     * @param limit   the number of items per page
     * @param sortBy  the attribute to sort the results by
     * @param sortDir the direction to sort the results (e.g., "asc" or "desc")
     * @param userId  the ID of the user whose free patterns are to be retrieved
     * @param spec    the specification for filtering the results
     * @return a {@link PaginationResponse} containing the paginated and filtered
     *         list of free patterns
     */
    @SuppressWarnings("ConstantValue")
    @Transactional(readOnly = true)
    @Override
    public PaginationResponse<FreePatternResponse> getAllByUser(
            int offset,
            int limit,
            String sortBy,
            String sortDir,
            String userId,
            Specification<FreePattern> spec) {
        Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
        Pageable pageable = PageRequest.of(offset, limit, sort);
        var filter = ((FilterSpecification<FreePattern>) spec).getFilter();

        // Tối ưu hóa: Sử dụng truy vấn COUNT riêng biệt
        long totalElements;
        List<FreePatternResponse> content;

        if (filter != null && ObjectUtils.isNotEmpty(filter.getChildren())) {
            var freePatternIds = freePatternRepositoryCustom.findAllIds(spec);
            content = freePatternRepository.getByUserAndIds(userId, freePatternIds, pageable).getContent();
            totalElements = freePatternIds.size();
        } else {
            // Sử dụng COUNT riêng biệt cho user
            totalElements = freePatternRepository.countByUserId(userId);
            content = freePatternRepository.getByUserWithPageable(userId, pageable).getContent();
        }

        // Thêm collection status cho từng pattern (chỉ khi user đã login)
        if (!content.isEmpty()) {
            // Kiểm tra xem user có login không
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var patternIds = content.stream()
                            .map(FreePatternResponse::getId)
                            .collect(Collectors.toSet());

                    List<Object[]> collectionResults = collectionFreePatternRepository.existFreePatternsInCollection(patternIds,
                            currentUser.getId());
                    Map<String, Boolean> collectionStatus = collectionResults.stream()
                            .collect(Collectors.toMap(
                                    result -> (String) result[0], // fp.id
                                    result -> (Boolean) result[1] // CASE WHEN EXISTS...
                            ));
                    content.forEach(
                            pattern -> pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false)));

                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.FREE_PATTERN, patternIds);
                    content.forEach(pattern -> pattern.setIsLiked(likedIds.contains(pattern.getId())));
                } catch (Exception e) {
                    // Nếu có lỗi, set tất cả patterns là false
                    content.forEach(pattern -> {
                        pattern.setInCollection(false);
                        pattern.setIsLiked(false);
                    });
                }
            } else {
                // Nếu user chưa login, set tất cả patterns là false
                content.forEach(pattern -> {
                    pattern.setInCollection(false);
                    pattern.setIsLiked(false);
                });
            }
        }

        // Tính toán thông tin phân trang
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

    /**
     * Retrieves a limited list of FreePatterns.
     *
     * @return A list of {@link FreePatternResponse} objects containing information
     *         about the FreePatterns.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    @Override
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

        // Thêm collection status cho từng pattern (chỉ khi user đã login)
        if (!patterns.isEmpty()) {
            // Kiểm tra xem user có login không
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var patternIds = patterns.stream()
                            .map(FreePatternResponse::getId)
                            .collect(Collectors.toSet());

                    List<Object[]> collectionResults = collectionFreePatternRepository.existFreePatternsInCollection(patternIds,
                            currentUser.getId());
                    Map<String, Boolean> collectionStatus = collectionResults.stream()
                            .collect(Collectors.toMap(
                                    result -> (String) result[0], // fp.id
                                    result -> (Boolean) result[1] // CASE WHEN EXISTS...
                            ));
                    patterns.forEach(
                            pattern -> pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false)));

                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.FREE_PATTERN, patternIds);
                    patterns.forEach(pattern -> pattern.setIsLiked(likedIds.contains(pattern.getId())));
                } catch (Exception e) {
                    // Nếu có lỗi, set tất cả patterns là false
                    patterns.forEach(pattern -> {
                        pattern.setInCollection(false);
                        pattern.setIsLiked(false);
                    });
                }
            } else {
                // Nếu user chưa login, set tất cả patterns là false
                patterns.forEach(pattern -> {
                    pattern.setInCollection(false);
                    pattern.setIsLiked(false);
                });
            }
        }

        return patterns;
    }

    /**
     * Get free pattern ids
     *
     * @param offset Page number
     * @param limit  Limit
     * @return List of free pattern ids
     */
    @Override
    public List<String> getFreePatternIds(int offset, int limit) {
        Pageable pageable = PageRequest.of(offset, limit);
        return freePatternRepository.getFreePatternIds(pageable);
    }

    /**
     * Retrieves detailed information for a specific FreePattern identified by the
     * given ID.
     *
     * @param id The unique identifier of the FreePattern.
     * @return A {@link FreePatternResponse} containing detailed information about
     *         the FreePattern.
     */
    @Transactional(readOnly = true)
    @Override
    public FreePatternResponse getDetail(String id) {
        var frep = freePatternRepository.findFrepById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.message(),
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.code()));
        var commentCount = commentRepository.countByFreePatternId(id);

        var isLiked = false;
        var inCollection = false;
        var currentUser = SecurityUtils.getCurrentUser();
        if (currentUser != null) {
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

    /**
     * Deletes a FreePattern identified by the given ID.
     *
     * @param id The unique identifier of the FreePattern to delete.
     */
    @Transactional
    @Override
    public void delete(String id) {
        var freePattern = findById(id);
        permissionService.checkUserPermission(freePattern);
        freePatternRepository.delete(freePattern);
    }

    /**
     * Deletes multiple FreePatterns identified by the given IDs.
     *
     * @param ids The list of unique identifiers of the FreePatterns to delete.
     */
    @Transactional
    @Override
    public void deleteAllById(List<String> ids) {
        var currentUser = SecurityUtils.getCurrentUser();
        if (currentUser == null) {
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

    /**
     * Get free patterns by collection id
     *
     * @param collectionId Collection id
     * @param offset       Page number
     * @param limit        Page size
     * @param sortBy       Sort by
     * @param sortDir      Sort direction
     * @return PaginationResponse
     */
    @Override
    public PaginationResponse<FreePatternResponse> getFreePatternsByCollectionId(
            String userId,
            String collectionId,
            int offset,
            int limit,
            String sortBy,
            String sortDir) {
        Pageable pageable = PageRequest.of(offset, limit, Sort.Direction.fromString(sortDir), sortBy);
        var frepResponse = freePatternRepository.getFrepsByCollection(userId, collectionId, pageable);

        if (!frepResponse.getContent().isEmpty()) {
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                var patternIds = frepResponse.getContent().stream()
                        .map(FreePatternResponse::getId)
                        .collect(Collectors.toSet());
                List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(), TargetType.FREE_PATTERN,
                        patternIds);
                Map<String, Boolean> collectionStatus = collectionFreePatternRepository
                        .existFreePatternsInCollection(patternIds, currentUser.getId())
                        .stream()
                        .collect(Collectors.toMap(
                                result -> (String) result[0],
                                result -> (Boolean) result[1]));
                frepResponse.getContent().forEach(pattern -> {
                    pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false));
                    pattern.setIsLiked(likedIds.contains(pattern.getId()));
                });
            } else {
                frepResponse.getContent().forEach(pattern -> {
                    pattern.setInCollection(false);
                    pattern.setIsLiked(false);
                });
            }
        }

        return PaginationMapper.toPagination(frepResponse);
    }

    @Override
    public FreePattern findById(String id) {
        return freePatternRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.message(),
                        ResultCode.MSG_FREE_PATTERN_NOT_FOUND.code()));
    }

    /**
     * Convert FreePattern entity to FreePatternResponse
     *
     * @param freePattern the entity to convert
     * @return FreePatternResponse
     */
    private FreePatternResponse convertToResponse(FreePattern freePattern) {
        var user = userService.getById(freePattern.getCreatedBy());
        var response = FreePatternMapper.INSTANCE.toResponse(freePattern);
        if (user != null) {
            response.setUserId(user.getId());
            response.setUsername(user.getName());
            response.setUserAvatar(user.getImageUrl());
        }
        return response;
    }

    @Override
    public boolean existByFreePatternAndUser(String freePatternId, User user) {
        if (user == null) {
            return false;
        }
        return collectionFreePatternRepository.existsByFreePatternAndUserOptimized(freePatternId, user.getId());
    }

    @Override
    public boolean existLikeByFreePatternAndUser(String freePatternId, User user) {
        if (user == null) {
            return false;
        }
        return likeRepository.existsByUserIdAndTargetIdAndTargetType(
                user.getId(), freePatternId, TargetType.FREE_PATTERN);
    }

    /**
     * Get liked free patterns by user id
     *
     * @param userId  User id
     * @param offset  Page number
     * @param limit   Page size
     * @param sortBy  Sort by
     * @param sortDir Sort direction
     * @return PaginationResponse
     */
    @Transactional(readOnly = true)
    @Override
    public PaginationResponse<FreePatternResponse> getLikedFreePatterns(
            String userId,
            int offset,
            int limit,
            String sortBy,
            String sortDir) {
        Pageable pageable = PageRequest.of(offset, limit, Sort.Direction.fromString(sortDir), sortBy);
        long totalElements = freePatternRepository.countLikedFreePatterns(userId);
        List<FreePatternResponse> content = freePatternRepository.getLikedFreePatterns(userId, pageable);

        if (!content.isEmpty()) {
            var currentUser = SecurityUtils.getCurrentUser();
            if (currentUser != null) {
                try {
                    var patternIds = content.stream()
                            .map(FreePatternResponse::getId)
                            .collect(Collectors.toSet());

                    List<Object[]> collectionResults = collectionFreePatternRepository.existFreePatternsInCollection(patternIds,
                            currentUser.getId());
                    Map<String, Boolean> collectionStatus = collectionResults.stream()
                            .collect(Collectors.toMap(
                                    result -> (String) result[0],
                                    result -> (Boolean) result[1]
                            ));
                    content.forEach(
                            pattern -> pattern.setInCollection(collectionStatus.getOrDefault(pattern.getId(), false)));

                    List<String> likedIds = likeRepository.findLikedTargetIds(currentUser.getId(),
                            TargetType.FREE_PATTERN, patternIds);
                    content.forEach(pattern -> pattern.setIsLiked(likedIds.contains(pattern.getId())));
                } catch (Exception e) {
                    log.warn("Failed to retrieve collection/liked status for user {}: {}", currentUser.getId(), e.getMessage());
                    content.forEach(pattern -> {
                        pattern.setInCollection(false);
                        pattern.setIsLiked(false);
                    });
                }
            } else {
                content.forEach(pattern -> {
                    pattern.setInCollection(false);
                    pattern.setIsLiked(false);
                });
            }
        }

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
}
