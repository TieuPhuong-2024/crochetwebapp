package org.crochet.payload.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.crochet.enums.RoleType;

@Data
public class UserUpdateRequest {
    @NotBlank(message = "User ID is required")
    private String id;
    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String name;
    private RoleType role;
}
