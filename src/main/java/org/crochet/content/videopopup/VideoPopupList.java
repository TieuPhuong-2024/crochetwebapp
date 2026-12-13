package org.crochet.content.videopopup;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.ArrayList;
import java.util.List;
import org.crochet.common.entity.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "video_popup_list")
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class VideoPopupList extends BaseEntity {
    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Convert(converter = VideoPopupClipListConverter.class)
    @Column(name = "clips", columnDefinition = "text", nullable = false)
    @Builder.Default
    private List<VideoPopupClip> clips = new ArrayList<>();
}
