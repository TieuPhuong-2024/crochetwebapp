package org.crochet.content.banner;

import lombok.extern.slf4j.Slf4j;
import org.crochet.common.entity.File;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.media.service.UploadLifecycleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class BannerService {
    private final BannerRepository bannerRepository;
    private final BannerTypeRepository bannerTypeRepository;
    private final UploadLifecycleService uploads;

    /**
     * Constructor
     *
     * @param bannerRepository     the banner repository
     * @param bannerTypeRepository the banner type repository
     * @param uploads              the upload lifecycle service
     */
    public BannerService(BannerRepository bannerRepository,
            BannerTypeRepository bannerTypeRepository, UploadLifecycleService uploads) {
        this.bannerRepository = bannerRepository;
        this.bannerTypeRepository = bannerTypeRepository;
        this.uploads = uploads;
    }

    /**
     * Create or update a banner
     *
     * @param requests the request object
     * @return the response object
     */
    @Transactional
    public List<BannerResponse> batchInsertOrUpdate(List<BannerRequest> requests) {
        List<Banner> banners = new ArrayList<>();
        List<Banner> existingBanners = bannerRepository.findAll();
        var references = new UploadLifecycleService.References();

        for (BannerRequest request : requests) {
            Banner banner;
            if (!StringUtils.hasText(request.getId())) {
                var bannerType = bannerTypeRepository.findById(request.getBannerTypeId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                ResultCode.MSG_BANNER_TYPE_NOT_FOUND.message(),
                                ResultCode.MSG_BANNER_TYPE_NOT_FOUND.code()));
                banner = BannerMapper.INSTANCE.toEntity(request);
                banner.setBannerType(bannerType);
            } else {
                banner = bannerRepository.findById(request.getId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                ResultCode.MSG_BANNER_NOT_FOUND.message(),
                                ResultCode.MSG_BANNER_NOT_FOUND.code()));
                BannerMapper.INSTANCE.partialUpdate(request, banner);
            }
            var file = new File();
            file.setFileName(banner.getFileName());
            file.setFileContent(banner.getFileContent());
            references.files(List.of(file)).content(banner.getContent());
            banners.add(banner);
        }
        uploads.attach(references);

        // Remove existing banners that are not in the new list
        existingBanners.removeAll(banners);
        bannerRepository.deleteAll(existingBanners);

        banners = bannerRepository.saveAll(banners);
        return banners.stream().map(BannerMapper.INSTANCE::toResponse).toList();
    }

    /**
     * Get all banners
     *
     * @return the list of banners
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<BannerResponse> getAll() {
        List<Banner> banners = bannerRepository.findActiveBanners();
        return BannerMapper.INSTANCE.toResponses(banners);
    }
}
