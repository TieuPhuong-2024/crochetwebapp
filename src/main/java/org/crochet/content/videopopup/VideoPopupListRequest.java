package org.crochet.content.videopopup;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class VideoPopupListRequest {
    @NotBlank
    private String title;

    private boolean active;

    @NotEmpty
    @Valid
    private List<VideoPopupClipPayload> clips;
}
