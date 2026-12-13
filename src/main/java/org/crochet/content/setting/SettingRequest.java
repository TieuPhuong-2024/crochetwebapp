package org.crochet.content.setting;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SettingRequest {
    @NotBlank(message = "Setting key is required")
    @Size(max = 255, message = "Setting key must not exceed 255 characters")
    private String key;
    private String value;
}
