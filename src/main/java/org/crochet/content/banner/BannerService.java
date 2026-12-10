package org.crochet.content.banner;


import java.util.List;

public interface BannerService {
    List<BannerResponse> batchInsertOrUpdate(List<BannerRequest> requests);

    List<BannerResponse> getAll();
}
