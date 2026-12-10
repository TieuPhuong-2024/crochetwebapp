package org.crochet.content.banner;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.crochet.common.enums.ResultCode;
import org.crochet.common.dto.ResponseData;
import org.crochet.common.util.ResponseUtil;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/banner-types")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "BearerAuth")
public class BannerTypeController {
    final BannerTypeService bannerTypeService;

    public BannerTypeController(BannerTypeService bannerTypeService) {
        this.bannerTypeService = bannerTypeService;
    }

    @ResponseStatus(HttpStatus.CREATED)
    @PostMapping
    public ResponseData<BannerTypeResponse> createOrUpdate(@Valid @RequestBody BannerTypeRequest request) {
        var res = bannerTypeService.createOrUpdate(request);
        return ResponseUtil.success(res);
    }

    @ResponseStatus(HttpStatus.OK)
    @DeleteMapping("/{id}")
    public ResponseData<String> delete(@PathVariable("id") String id) {
        bannerTypeService.delete(id);
        return ResponseUtil.success(ResultCode.MSG_DELETE_SUCCESS.message());
    }

    @ResponseStatus(HttpStatus.OK)
    @GetMapping
    public ResponseData<List<BannerTypeResponse>> getAll() {
        var res = bannerTypeService.getAll();
        return ResponseUtil.success(res);
    }

    @ResponseStatus(HttpStatus.OK)
    @GetMapping("/{id}")
    public ResponseData<BannerTypeResponse> getById(@PathVariable("id") String id) {
        var res = bannerTypeService.getById(id);
        return ResponseUtil.success(res);
    }
}
