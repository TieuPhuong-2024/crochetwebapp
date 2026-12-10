package org.crochet.content.home;

import org.crochet.blog.dto.BlogPostResponse;
import org.crochet.catalog.freepattern.FreePatternResponse;
import org.crochet.catalog.pattern.PatternResponse;
import org.crochet.catalog.product.ProductResponse;
import org.crochet.content.banner.BannerResponse;

import java.util.List;

public record HomeResponse(
        List<ProductResponse> products,
        List<PatternResponse> patterns,
        List<FreePatternResponse> freePatterns,
        List<BannerResponse> banners,
        List<BlogPostResponse> blogs) {
}
