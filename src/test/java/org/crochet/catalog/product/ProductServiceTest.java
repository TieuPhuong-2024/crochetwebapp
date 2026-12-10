package org.crochet.catalog.product;

import com.turkraft.springfilter.converter.FilterSpecification;
import org.crochet.catalog.category.Category;
import org.crochet.catalog.category.CategoryService;
import org.crochet.common.dto.FileResponse;
import org.crochet.common.enums.CurrencyCode;
import org.crochet.common.enums.TargetType;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.content.setting.Setting;
import org.crochet.content.setting.SettingUtil;
import org.crochet.engagement.comment.CommentRepository;
import org.crochet.engagement.interaction.LikeRepository;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.user.entity.User;
import org.crochet.user.enums.RoleType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepo;

    @Mock
    private CategoryService categoryService;

    @Mock
    private SettingUtil settingUtil;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private LikeRepository likeRepository;

    @Mock
    private UploadLifecycleService uploads;

    @InjectMocks
    private ProductService productService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createOrUpdate_createsProductAndAttachesUploads_whenIdIsBlank() {
        var category = new Category();
        category.setId("cat-1");
        category.setName("Yarn");

        var request = ProductRequest.builder()
                .id("   ")
                .categoryId("cat-1")
                .name("Cotton Yarn")
                .description("Soft cotton yarn")
                .price(45000)
                .currencyCode(CurrencyCode.VND)
                .content("<p>Details</p>")
                .images(List.of(new FileResponse("yarn.jpg", "https://cdn.test/yarn.jpg", 0)))
                .build();

        when(categoryService.findById("cat-1")).thenReturn(category);

        productService.createOrUpdate(request);

        var uploadCaptor = ArgumentCaptor.forClass(UploadLifecycleService.References.class);
        var productCaptor = ArgumentCaptor.forClass(Product.class);
        var order = inOrder(categoryService, uploads, productRepo);
        order.verify(categoryService).findById("cat-1");
        order.verify(uploads).attach(uploadCaptor.capture());
        order.verify(productRepo).save(productCaptor.capture());

        Product saved = productCaptor.getValue();
        assertThat(saved.getCategory()).isSameAs(category);
        assertThat(saved.getName()).isEqualTo("Cotton Yarn");
        assertThat(saved.getPrice()).isEqualTo(45000);
        assertThat(saved.getCurrencyCode()).isEqualTo(CurrencyCode.VND);
        assertThat(saved.getImages()).hasSize(1);

        UploadLifecycleService.References refs = uploadCaptor.getValue();
        assertThat(refs.files()).hasSize(1);
        assertThat(refs.contents()).containsExactly("<p>Details</p>", "Soft cotton yarn");
    }

    @Test
    void createOrUpdate_updatesExistingProductAndAttachesUploads_whenIdIsPresent() {
        var existing = new Product();
        existing.setId("prod-1");
        existing.setName("Old Yarn");
        existing.setDescription("Old desc");
        existing.setPrice(30000);
        existing.setCurrencyCode(CurrencyCode.VND);

        var request = ProductRequest.builder()
                .id("prod-1")
                .name("Updated Yarn")
                .description("New desc")
                .content("<p>Updated</p>")
                .price(50000)
                .currencyCode(CurrencyCode.VND)
                .build();

        when(productRepo.findProductById("prod-1")).thenReturn(Optional.of(existing));

        productService.createOrUpdate(request);

        var order = inOrder(uploads, productRepo);
        order.verify(uploads).attach(any(UploadLifecycleService.References.class));
        order.verify(productRepo).save(existing);

        assertThat(existing.getName()).isEqualTo("Updated Yarn");
        assertThat(existing.getDescription()).isEqualTo("New desc");
        assertThat(existing.getPrice()).isEqualTo(50000);
        verify(categoryService, never()).findById(any());
    }

    @Test
    void createOrUpdate_throwsResourceNotFound_whenUpdatingMissingProduct() {
        var request = ProductRequest.builder()
                .id("missing-id")
                .name("Missing")
                .build();

        when(productRepo.findProductById("missing-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.createOrUpdate(request))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(uploads, never()).attach(any());
        verify(productRepo, never()).save(any(Product.class));
    }

    @Test
    void getDetail_returnsEnrichedProductResponse_whenAuthenticated() {
        authenticateAs("user-1", RoleType.USER);

        var category = new Category();
        category.setId("cat-1");
        category.setName("Hooks");

        var product = new Product();
        product.setId("prod-1");
        product.setName("Ergonomic Hook");
        product.setPrice(12.5);
        product.setCurrencyCode(CurrencyCode.USD);
        product.setCategory(category);
        product.setViewCount(42L);
        product.setLikeCount(9L);

        when(productRepo.findProductById("prod-1")).thenReturn(Optional.of(product));
        when(commentRepository.countByProductId("prod-1")).thenReturn(5L);
        when(likeRepository.existsByUserIdAndTargetIdAndTargetType("user-1", "prod-1", TargetType.PRODUCT))
                .thenReturn(true);

        ProductResponse detail = productService.getDetail("prod-1");

        assertThat(detail.getId()).isEqualTo("prod-1");
        assertThat(detail.getName()).isEqualTo("Ergonomic Hook");
        assertThat(detail.getCommentCount()).isEqualTo(5L);
        assertThat(detail.getViewCount()).isEqualTo(42L);
        assertThat(detail.getLikeCount()).isEqualTo(9L);
        assertThat(detail.getIsLiked()).isTrue();
    }

    @Test
    void getDetail_defaultsNullCountsAndAnonymousLikedFlag_whenUnauthenticated() {
        var product = new Product();
        product.setId("prod-2");
        product.setName("Stitch Marker");
        product.setViewCount(null);
        product.setLikeCount(null);

        when(productRepo.findProductById("prod-2")).thenReturn(Optional.of(product));
        when(commentRepository.countByProductId("prod-2")).thenReturn(0L);

        ProductResponse detail = productService.getDetail("prod-2");

        assertThat(detail.getViewCount()).isEqualTo(0L);
        assertThat(detail.getLikeCount()).isEqualTo(0L);
        assertThat(detail.getIsLiked()).isFalse();
        verify(likeRepository, never()).existsByUserIdAndTargetIdAndTargetType(any(), any(), any());
    }

    @Test
    void getDetail_throwsResourceNotFound_whenProductMissing() {
        when(productRepo.findProductById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productService.getDetail("missing"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void delete_delegatesToRepositoryDeleteById() {
        productService.delete("prod-1");

        verify(productRepo).deleteById("prod-1");
    }

    @Test
    void deleteMultiple_delegatesToRepositoryDeleteMultiple() {
        List<String> ids = List.of("prod-1", "prod-2");

        productService.deleteMultiple(ids);

        verify(productRepo).deleteMultiple(ids);
    }

    @Test
    void getProducts_noFilterOrCategory_enrichesLikedStatusForAuthenticatedUser() {
        authenticateAs("user-1", RoleType.USER);
        @SuppressWarnings("unchecked")
        FilterSpecification<Product> spec = mock(FilterSpecification.class);
        when(spec.getFilter()).thenReturn(null);

        var p1 = ProductResponse.builder().id("prod-1").name("Yarn A").build();
        var p2 = ProductResponse.builder().id("prod-2").name("Yarn B").build();
        when(productRepo.findProductWithPageable(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p1, p2), PageRequest.of(0, 10), 2));
        when(likeRepository.findLikedTargetIds("user-1", TargetType.PRODUCT, Set.of("prod-1", "prod-2")))
                .thenReturn(List.of("prod-1"));

        var result = productService.getProducts(0, 10, "createdDate", "DESC", null, spec);

        assertThat(result.getContents()).hasSize(2);
        assertThat(result.getTotalElements()).isEqualTo(2L);
        assertThat(p1.getIsLiked()).isTrue();
        assertThat(p2.getIsLiked()).isFalse();
    }

    @Test
    void getProducts_withCategoryFilter_queriesMatchingIdsAndHandlesLikeFallback() {
        authenticateAs("user-1", RoleType.USER);
        @SuppressWarnings("unchecked")
        FilterSpecification<Product> spec = mock(FilterSpecification.class);
        @SuppressWarnings("unchecked")
        Specification<Product> combinedSpec = mock(Specification.class);
        when(spec.getFilter()).thenReturn(null);
        when(spec.and(ArgumentMatchers.<Specification<Product>>any())).thenReturn(combinedSpec);

        var entity = new Product();
        entity.setId("prod-1");
        var response = ProductResponse.builder().id("prod-1").name("Filtered Yarn").build();

        when(productRepo.findAll(combinedSpec)).thenReturn(List.of(entity));
        when(productRepo.findProductWithIds(eq(List.of("prod-1")), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(response), PageRequest.of(0, 10), 1));
        when(likeRepository.findLikedTargetIds("user-1", TargetType.PRODUCT, Set.of("prod-1")))
                .thenThrow(new RuntimeException("DB timeout"));

        var result = productService.getProducts(0, 10, "name", "ASC", "cat-1", spec);

        assertThat(result.getContents()).containsExactly(response);
        assertThat(response.getIsLiked()).isFalse();
        verify(productRepo, never()).findProductWithPageable(any());
    }

    @Test
    void getProductIds_delegatesWithPageable() {
        when(productRepo.getProductIds(PageRequest.of(1, 20)))
                .thenReturn(List.of("prod-1", "prod-2"));

        assertThat(productService.getProductIds(1, 20)).containsExactly("prod-1", "prod-2");
    }

    @Test
    void getLimitedProducts_returnsEmptyList_whenSettingsMapIsEmpty() {
        when(settingUtil.getSettingsMap()).thenReturn(Collections.emptyMap());

        List<ProductResponse> result = productService.getLimitedProducts();

        assertThat(result).isEmpty();
        verify(productRepo, never()).findLimitedNumProduct(any());
    }

    @Test
    void getLimitedProducts_usesConfiguredSettingsAndEnrichesLikes() {
        authenticateAs("user-1", RoleType.USER);
        var item = ProductResponse.builder().id("prod-1").name("Featured Yarn").build();

        when(settingUtil.getSettingsMap()).thenReturn(Map.of(
                "homepage.product.direction", new Setting("homepage.product.direction", "asc"),
                "homepage.product.orderBy", new Setting("homepage.product.orderBy", "name"),
                "homepage.product.limit", new Setting("homepage.product.limit", "6")
        ));
        when(productRepo.findLimitedNumProduct(any(Pageable.class))).thenReturn(List.of(item));
        when(likeRepository.findLikedTargetIds("user-1", TargetType.PRODUCT, Set.of("prod-1")))
                .thenReturn(List.of("prod-1"));

        List<ProductResponse> result = productService.getLimitedProducts();

        var pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(productRepo).findLimitedNumProduct(pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(6);
        assertThat(pageableCaptor.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "name"));
        assertThat(result).containsExactly(item);
        assertThat(item.getIsLiked()).isTrue();
    }

    @Test
    void getLimitedProducts_setsIsLikedFalse_whenAnonymous() {
        var item = ProductResponse.builder().id("prod-1").build();

        when(settingUtil.getSettingsMap()).thenReturn(Map.of(
                "homepage.product.limit", new Setting("homepage.product.limit", "4")
        ));
        when(productRepo.findLimitedNumProduct(any(Pageable.class))).thenReturn(List.of(item));

        List<ProductResponse> result = productService.getLimitedProducts();

        assertThat(result).containsExactly(item);
        assertThat(item.getIsLiked()).isFalse();
        verify(likeRepository, never()).findLikedTargetIds(any(), any(), any());
    }

    private void authenticateAs(String userId, RoleType role) {
        var user = new User();
        user.setId(userId);
        user.setRole(role);
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
