package org.crochet.catalog.category;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class CategoryResponse {
    private String id;
    private String name;
    private String nameEn;
    private List<CategoryResponse> children;
}
