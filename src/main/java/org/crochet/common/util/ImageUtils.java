package org.crochet.common.util;

import org.crochet.common.dto.FileResponse;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

public class ImageUtils {
    /**
     * Sort files by last modified date and assign order
     *
     * @param <T>   Type of file extending FileResponse
     * @param files Collection of files to sort
     * @return Sorted list of files with order assigned, or empty list if input is empty
     */
    public static <T extends FileResponse> List<T> sortFiles(Collection<T> files) {
        if (CollectionUtils.isEmpty(files)) {
            return List.of();
        }

        List<T> sortedFiles = files.stream()
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(
                                FileResponse::getLastModified,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .reversed()
                )
                .toList();

        AtomicInteger order = new AtomicInteger(0);
        sortedFiles.forEach(file -> file.setOrder(order.getAndIncrement()));

        return sortedFiles;
    }
}
