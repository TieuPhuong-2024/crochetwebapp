package org.crochet.catalog.freepattern;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.crochet.catalog.pattern.ChartStatus;

import java.util.List;
import org.crochet.catalog.category.CategoryResponse;
import org.crochet.common.dto.FileResponse;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FreePatternResponse {
    private String id;
    private String name;
    private String description;
    private String author;
    @JsonProperty("is_home")
    private Boolean isHome;
    private String link;
    private String content;
    private ChartStatus status;
    private String userId;
    private String username;
    private String userAvatar;
    private List<FileResponse> images;
    private long commentCount;
    private List<FileResponse> files;
    private CategoryResponse category;
    private String fileContent;
    
    @JsonProperty("in_collection")
    private Boolean inCollection;

    private long likeCount;
    private long viewCount;
    
    @JsonProperty("is_liked")
    private Boolean isLiked;

    public FreePatternResponse(String id,
                               String name,
                               String description,
                               String author,
                               ChartStatus status,
                               String fileContent,
                               String username,
                               String userAvatar,
                               String userId,
                               long viewCount,
                               long likeCount) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.author = author;
        this.status = status;
        this.fileContent = fileContent;
        this.userId = userId;
        this.username = username;
        this.userAvatar = userAvatar;
        this.viewCount = viewCount;
        this.likeCount = likeCount;
    }

    public FreePatternResponse(String id,
                               String name,
                               String description,
                               String author,
                               ChartStatus status,
                               String fileContent,
                               long viewCount,
                               long likeCount) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.author = author;
        this.status = status;
        this.fileContent = fileContent;
        this.viewCount = viewCount;
        this.likeCount = likeCount;
    }
}
