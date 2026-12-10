package org.crochet.content.videopopup;

import org.crochet.common.enums.ResultCode;
import org.crochet.common.exception.BadRequestException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.common.entity.File;
import org.crochet.media.service.UploadLifecycleService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class VideoPopupListServiceImpl implements VideoPopupListService {
    private static final Pattern SAFE_INTERNAL_PATH = Pattern.compile("^/[^/\\\\].*");

    private final VideoPopupListRepository videoPopupListRepository;
    private final UploadLifecycleService uploads;

    public VideoPopupListServiceImpl(VideoPopupListRepository videoPopupListRepository, UploadLifecycleService uploads) {
        this.videoPopupListRepository = videoPopupListRepository;
        this.uploads = uploads;
    }

    @Transactional(readOnly = true)
    @Override
    public List<VideoPopupListResponse> getActive() {
        return VideoPopupListMapper.INSTANCE.toResponses(videoPopupListRepository.findByActiveTrueOrderByCreatedDateDesc());
    }

    @Transactional(readOnly = true)
    @Override
    public List<VideoPopupListResponse> getAll() {
        return VideoPopupListMapper.INSTANCE.toResponses(videoPopupListRepository.findAllByOrderByCreatedDateDesc());
    }

    @Transactional
    @Override
    public VideoPopupListResponse create(VideoPopupListRequest request) {
        List<VideoPopupClip> clips = validateAndNormalizeClips(request.getClips());
        attachUploads(clips);

        VideoPopupList entity = VideoPopupList.builder()
                .title(request.getTitle().trim())
                .active(request.isActive())
                .clips(new ArrayList<>(clips))
                .build();

        return VideoPopupListMapper.INSTANCE.toResponse(videoPopupListRepository.save(entity));
    }

    @Transactional
    @Override
    public VideoPopupListResponse update(String id, VideoPopupListRequest request) {
        VideoPopupList entity = findOrThrow(id);
        List<VideoPopupClip> clips = validateAndNormalizeClips(request.getClips());
        attachUploads(clips);

        entity.setTitle(request.getTitle().trim());
        entity.setActive(request.isActive());
        entity.setClips(new ArrayList<>(clips));

        return VideoPopupListMapper.INSTANCE.toResponse(videoPopupListRepository.save(entity));
    }

    @Transactional
    @Override
    public void delete(String id) {
        VideoPopupList entity = findOrThrow(id);
        videoPopupListRepository.delete(entity);
    }

    private VideoPopupList findOrThrow(String id) {
        return videoPopupListRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        ResultCode.MSG_VIDEO_POPUP_LIST_NOT_FOUND.message(),
                        ResultCode.MSG_VIDEO_POPUP_LIST_NOT_FOUND.code()));
    }

    private List<VideoPopupClip> validateAndNormalizeClips(List<VideoPopupClipPayload> payloads) {
        List<VideoPopupClip> normalized = new ArrayList<>(payloads.size());
        for (VideoPopupClipPayload payload : payloads) {
            VideoPopupClip clip = VideoPopupListMapper.INSTANCE.toClip(payload);
            String videoUrl = trimToNull(clip.getVideoUrl());
            if (videoUrl == null || !isHttpUrl(videoUrl)) {
                throw new BadRequestException(
                        ResultCode.MSG_VIDEO_POPUP_LIST_INVALID_VIDEO_URL.message(),
                        ResultCode.MSG_VIDEO_POPUP_LIST_INVALID_VIDEO_URL.code());
            }
            clip.setVideoUrl(videoUrl);
            clip.setVideoFileName(trimToNull(clip.getVideoFileName()));
            clip.setLabel(trimToNull(clip.getLabel()));

            String ctaUrl = trimToNull(clip.getCtaUrl());
            if (ctaUrl != null && !isSafeCtaUrl(ctaUrl)) {
                throw new BadRequestException(
                        ResultCode.MSG_VIDEO_POPUP_LIST_INVALID_CTA.message(),
                        ResultCode.MSG_VIDEO_POPUP_LIST_INVALID_CTA.code());
            }
            clip.setCtaUrl(ctaUrl);
            normalized.add(clip);
        }
        return normalized;
    }

    private void attachUploads(List<VideoPopupClip> clips) {
        var references = new UploadLifecycleService.References();
        List<File> files = new ArrayList<>();
        for (VideoPopupClip clip : clips) {
            if (clip.getVideoFileName() != null) {
                var file = new File();
                file.setFileName(clip.getVideoFileName());
                file.setFileContent(clip.getVideoUrl());
                files.add(file);
            } else {
                references.urls(clip.getVideoUrl());
            }
        }
        references.files(files);
        uploads.attach(references);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isSafeCtaUrl(String url) {
        return SAFE_INTERNAL_PATH.matcher(url).matches() || isHttpUrl(url);
    }

    private static boolean isHttpUrl(String url) {
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && host != null && !host.isBlank();
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
