package org.crochet.repository;

import jakarta.persistence.QueryHint;
import org.crochet.model.FreePattern;
import org.crochet.payload.response.FreePatternResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.hibernate.jpa.HibernateHints.HINT_FETCH_SIZE;
import static org.hibernate.jpa.HibernateHints.HINT_READ_ONLY;

@Repository
public interface FreePatternRepository extends JpaRepository<FreePattern, String>,
        JpaSpecificationExecutor<FreePattern> {

    @EntityGraph(attributePaths = {"category", "images", "collectionFreePatterns"})
    @Query("""
            SELECT
              f
            FROM
              FreePattern f
            WHERE
              f.id =:id
            """)
    Optional<FreePattern> findFrepById(@Param("id") String id);

    @Query("""
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN fp.images i WITH i.order = 0
              LEFT JOIN User u ON fp.createdBy = u.id
            WHERE
              fp.isHome = TRUE
            """)
    List<FreePatternResponse> findLimitedNumFreePattern(Pageable pageable);

    @Query(value = """
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN User u ON fp.createdBy = u.id
              LEFT JOIN fp.images i
            WITH
              i.order = 0
            WHERE
              fp.id IN :ids
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_FETCH_SIZE, value = "50"),
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    Page<FreePatternResponse> getFrepByIds(@Param("ids") List<String> ids, Pageable pageable);

    @Query(value = """
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN User u ON fp.createdBy = u.id
              LEFT JOIN fp.images i
            WITH
              i.order = 0
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_FETCH_SIZE, value = "50"),
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    Page<FreePatternResponse> getFrepWithPageable(Pageable pageable);

    @Query("select f.id from FreePattern f order by f.createdDate desc")
    List<String> getFreePatternIds(Pageable pageable);

    @Query("""
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN User u ON fp.createdBy = u.id
              LEFT JOIN fp.images i WITH i.order = 0
            WHERE
              u.id =:userId
              AND fp.id IN :ids
            """)
    Page<FreePatternResponse> getByUserAndIds(@Param("userId") String userId, @Param("ids") List<String> ids,
                                              Pageable pageable);

    @Query("""
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN User u ON fp.createdBy = u.id
              LEFT JOIN fp.images i WITH i.order = 0
            WHERE
              u.id =:userId
            """)
    Page<FreePatternResponse> getByUserWithPageable(@Param("userId") String userId, Pageable pageable);

    @Query("""
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN fp.images i WITH i.order = 0
              JOIN fp.collectionFreePatterns cf
              JOIN cf.collection c
              LEFT JOIN User u ON u.id = fp.createdBy
            WHERE
              c.id = :colId
              AND c.user.id = :userId
            ORDER BY cf.createdDate DESC
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_FETCH_SIZE, value = "50"),
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    Page<FreePatternResponse> getFrepsByCollection(@Param("userId") String userId,
                                                   @Param("colId") String collectionId,
                                                   Pageable pageable);

    @Transactional
    @Modifying
    @Query("""
            DELETE FROM FreePattern f
            WHERE
              f.id IN :ids
              AND f.createdBy =:userId
            """)
    void deleteAllByIdAndCreatedBy(
            @Param("ids") List<String> ids,
            @Param("userId") String userId);

    // Tối ưu hóa: Truy vấn COUNT riêng biệt không cần JOIN với users và images
    @Query("""
            SELECT COUNT(fp.id)
            FROM FreePattern fp
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    long countAllFreePatterns();

    // Tối ưu hóa: Truy vấn COUNT với filter theo user
    @Query("""
            SELECT COUNT(fp.id)
            FROM FreePattern fp
            WHERE fp.createdBy = :userId
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    long countByUserId(@Param("userId") String userId);

    // Tối ưu hóa: Truy vấn COUNT với filter theo category (bao gồm parent categories)
    @Query("""
            SELECT COUNT(fp.id)
            FROM FreePattern fp
            WHERE fp.category.id = :categoryId
            OR fp.category.parent.id = :categoryId
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    long countByCategoryId(@Param("categoryId") String categoryId);

    @Modifying
    @Query("UPDATE FreePattern fp SET fp.viewCount = fp.viewCount + 1 WHERE fp.id = :id")
    int incrementViewCount(@Param("id") String id);

    @Modifying
    @Query("UPDATE FreePattern fp SET fp.likeCount = fp.likeCount + 1 WHERE fp.id = :id")
    int incrementLikeCount(@Param("id") String id);

    @Modifying
    @Query("UPDATE FreePattern fp SET fp.likeCount = CASE WHEN fp.likeCount > 0 THEN fp.likeCount - 1 ELSE 0 END WHERE fp.id = :id")
    int decrementLikeCount(@Param("id") String id);

    @Query("""
            SELECT
              new org.crochet.payload.response.FreePatternResponse (
                fp.id,
                fp.name,
                fp.description,
                fp.author,
                fp.status,
                i.fileContent,
                u.name,
                u.imageUrl,
                u.id,
                fp.viewCount,
                fp.likeCount
              )
            FROM
              FreePattern fp
              LEFT JOIN User u ON fp.createdBy = u.id
              LEFT JOIN fp.images i WITH i.order = 0
            WHERE
              fp.id IN (
                SELECT l.targetId FROM Like l
                WHERE l.user.id = :userId
                AND l.targetType = org.crochet.enums.TargetType.FREE_PATTERN
              )
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_FETCH_SIZE, value = "50"),
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    List<FreePatternResponse> getLikedFreePatterns(@Param("userId") String userId, Pageable pageable);

    @Query("""
            SELECT COUNT(fp.id)
            FROM FreePattern fp
            WHERE fp.id IN (
                SELECT l.targetId FROM Like l
                WHERE l.user.id = :userId
                AND l.targetType = org.crochet.enums.TargetType.FREE_PATTERN
            )
            """)
    @QueryHints(value = {
            @QueryHint(name = HINT_READ_ONLY, value = "true")
    })
    long countLikedFreePatterns(@Param("userId") String userId);

}