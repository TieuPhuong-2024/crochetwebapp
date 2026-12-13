package org.crochet.catalog.freepattern;

import org.crochet.catalog.category.Category;
import org.crochet.catalog.category.CategoryService;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.exception.UnauthorizedException;
import org.crochet.media.service.UploadLifecycleService;
import org.crochet.security.PermissionService;
import org.crochet.user.entity.User;
import org.crochet.user.enums.RoleType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FreePatternCommandServiceTest {
    @Mock private FreePatternRepository freePatternRepository;
    @Mock private PermissionService permissionService;
    @Mock private CategoryService categoryService;
    @Mock private UploadLifecycleService uploads;

    @InjectMocks private FreePatternCommandService commandService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createOrUpdate_createsNewPattern_whenIdIsBlank() {
        var category = new Category();
        category.setId("cat-1");
        var request = new FreePatternRequest();
        request.setId("   ");
        request.setCategoryId("cat-1");
        request.setName("Amigurumi Bear");
        request.setDescription("Cute bear");

        when(categoryService.findById("cat-1")).thenReturn(category);

        commandService.createOrUpdate(request);

        var captor = ArgumentCaptor.forClass(FreePattern.class);
        verify(freePatternRepository).save(captor.capture());
        assertThat(captor.getValue().getCategory()).isSameAs(category);
        assertThat(captor.getValue().getName()).isEqualTo("Amigurumi Bear");
        verify(permissionService, never()).checkUserPermission(any());
        verify(uploads).attach(any());
    }

    @Test
    void createOrUpdate_updatesExistingPattern_afterCheckingPermission() {
        var existing = new FreePattern();
        existing.setId("fp-1");
        existing.setName("Old Name");

        var request = new FreePatternRequest();
        request.setId("fp-1");
        request.setName("Updated Name");

        when(freePatternRepository.findById("fp-1")).thenReturn(Optional.of(existing));

        commandService.createOrUpdate(request);

        var order = inOrder(permissionService, uploads, freePatternRepository);
        order.verify(permissionService).checkUserPermission(existing);
        order.verify(uploads).attach(any());
        order.verify(freePatternRepository).save(existing);
        assertThat(existing.getName()).isEqualTo("Updated Name");
        verify(categoryService, never()).findById(any());
    }

    @Test
    void createOrUpdate_changesCategory_whenUpdatingExistingPattern() {
        var previousCategory = new Category();
        previousCategory.setId("cat-old");
        var newCategory = new Category();
        newCategory.setId("cat-new");
        var existing = new FreePattern();
        existing.setId("fp-1");
        existing.setCategory(previousCategory);

        var request = FreePatternRequest.builder()
                .id("fp-1")
                .name("Tam đạo trà")
                .categoryId("cat-new")
                .build();

        when(freePatternRepository.findById("fp-1")).thenReturn(Optional.of(existing));
        when(categoryService.findById("cat-new")).thenReturn(newCategory);

        commandService.createOrUpdate(request);

        var order = inOrder(permissionService, categoryService, freePatternRepository);
        order.verify(permissionService).checkUserPermission(existing);
        order.verify(categoryService).findById("cat-new");
        order.verify(freePatternRepository).save(existing);
        assertThat(existing.getCategory()).isSameAs(newCategory);
    }

    @Test
    void createOrUpdate_throwsResourceNotFound_whenUpdatingMissingPattern() {
        var request = new FreePatternRequest();
        request.setId("missing-id");
        when(freePatternRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.createOrUpdate(request))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(uploads, never()).attach(any());
        verify(freePatternRepository, never()).save(any(FreePattern.class));
    }

    @Test
    void delete_checksPermissionAndDeletesEntity() {
        var existing = new FreePattern();
        existing.setId("fp-1");
        when(freePatternRepository.findById("fp-1")).thenReturn(Optional.of(existing));

        commandService.delete("fp-1");

        var order = inOrder(permissionService, freePatternRepository);
        order.verify(permissionService).checkUserPermission(existing);
        order.verify(freePatternRepository).delete(existing);
    }

    @Test
    void delete_throwsResourceNotFound_whenPatternMissing() {
        when(freePatternRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> commandService.delete("missing-id"))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(freePatternRepository, never()).delete(any(FreePattern.class));
    }

    @Test
    void deleteAllById_throwsUnauthorized_whenNoAuthenticatedUser() {
        SecurityContextHolder.clearContext();

        assertThatThrownBy(() -> commandService.deleteAllById(List.of("fp-1", "fp-2")))
                .isInstanceOf(UnauthorizedException.class);

        verify(freePatternRepository, never()).deleteAllById(any());
        verify(freePatternRepository, never()).deleteAllByIdAndCreatedBy(any(), any());
    }

    @Test
    void deleteAllById_deletesAll_whenCurrentUserIsAdmin() {
        authenticateAs("admin-1", RoleType.ADMIN);
        var ids = List.of("fp-1", "fp-2");

        commandService.deleteAllById(ids);

        verify(freePatternRepository).deleteAllById(ids);
        verify(freePatternRepository, never()).deleteAllByIdAndCreatedBy(any(), any());
    }

    @Test
    void deleteAllById_deletesOnlyOwnedPatterns_whenCurrentUserIsRegularUser() {
        authenticateAs("user-1", RoleType.USER);
        var ids = List.of("fp-1", "fp-2");

        commandService.deleteAllById(ids);

        verify(freePatternRepository).deleteAllByIdAndCreatedBy(ids, "user-1");
        verify(freePatternRepository, never()).deleteAllById(any());
    }

    private void authenticateAs(String userId, RoleType role) {
        var user = new User();
        user.setId(userId);
        user.setRole(role);
        var auth = new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
