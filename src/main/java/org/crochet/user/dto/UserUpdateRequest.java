package org.crochet.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.crochet.user.enums.RoleType;

@Data
public class UserUpdateRequest {
    @NotBlank(message = "User ID is required")
    private String id;
    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String name;
    private RoleType role;
}
