package org.crochet.service.impl;

import org.crochet.enums.ResultCode;
import org.crochet.exception.ResourceNotFoundException;
import org.crochet.mapper.BannerTypeMapper;
import org.crochet.model.BannerType;
import org.crochet.payload.request.BannerTypeRequest;
import org.crochet.payload.response.BannerTypeResponse;
import org.crochet.repository.BannerTypeRepository;
import org.crochet.service.BannerTypeService;
import org.crochet.util.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class BannerTypeServiceImpl implements BannerTypeService {
    final BannerTypeRepository bannerTypeRepository;

    /**
     * Constructor
     *
     * @param bannerTypeRepository BannerTypeRepository
     */
    public BannerTypeServiceImpl(BannerTypeRepository bannerTypeRepository) {
        this.bannerTypeRepository = bannerTypeRepository;
    }

    /**
     * Create or update banner type
     *
     * @param request BannerTypeRequest
     * @return BannerTypeResponse
     */
    @Transactional
    @Override
    public BannerTypeResponse createOrUpdate(BannerTypeRequest request) {
        BannerType bannerType;
        if (!ObjectUtils.hasText(request.getId())) {
            bannerType = new BannerType();
        } else {
            bannerType = bannerTypeRepository.findById(request.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            ResultCode.MSG_BANNER_TYPE_NOT_FOUND.message(),
                            ResultCode.MSG_BANNER_TYPE_NOT_FOUND.code()
                    ));
        }
        BannerTypeMapper.INSTANCE.partialUpdate(request, bannerType);
        bannerType = bannerTypeRepository.save(bannerType);
        return BannerTypeMapper.INSTANCE.toResponse(bannerType);
    }

    /**
     * Delete banner type
     *
     * @param id String
     */
    @Transactional
    @Override
    public void delete(String id) {
        bannerTypeRepository.deleteById(id);
    }

    /**
     * Get all banner types
     *
     * @return List of BannerTypeResponse
     */
    @Override
    public List<BannerTypeResponse> getAll() {
        return BannerTypeMapper.INSTANCE.toResponses(bannerTypeRepository.findAll());
    }

    /**
     * Get banner type by id
     *
     * @param id String
     * @return BannerTypeResponse
     */
    @Override
    public BannerTypeResponse getById(String id) {
        var banner = bannerTypeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_BANNER_TYPE_NOT_FOUND.message(),
                        ResultCode.MSG_BANNER_TYPE_NOT_FOUND.code()
                ));
        return BannerTypeMapper.INSTANCE.toResponse(banner);
    }
}
