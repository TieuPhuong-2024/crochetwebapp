package org.crochet.catalog.freepattern;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import org.crochet.catalog.pattern.ChartStatus;
import org.crochet.common.dto.FileResponse;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FreePatternRequest {
    private String id;
    @JsonProperty("category_id")
    private String categoryId;
    @NotBlank(message = "Name is required")
    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String name;
    private String description;
    @Size(max = 255, message = "Author must not exceed 255 characters")
    private String author;
    @JsonProperty("is_home")
    private Boolean isHome;
    private String link;
    private String content;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private ChartStatus status;
    private List<FileResponse> images;
    private List<FileResponse> files;
}
