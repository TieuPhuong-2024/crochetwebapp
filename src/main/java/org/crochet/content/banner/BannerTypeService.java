package org.crochet.content.banner;


import java.util.List;

public interface BannerTypeService {
    BannerTypeResponse createOrUpdate(BannerTypeRequest request);

    void delete(String id);

    List<BannerTypeResponse> getAll();

    BannerTypeResponse getById(String id);
}
