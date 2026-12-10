package org.crochet.content.home;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import org.crochet.blog.dto.BlogPostResponse;
import org.crochet.catalog.freepattern.FreePatternResponse;
import org.crochet.catalog.pattern.PatternResponse;
import org.crochet.catalog.product.ProductResponse;
import org.crochet.content.banner.BannerResponse;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HomeResponse {
    private List<ProductResponse> products;
    private List<PatternResponse> patterns;
    private List<FreePatternResponse> freePatterns;
    private List<BannerResponse> banners;
    private List<BlogPostResponse> blogs;
}
