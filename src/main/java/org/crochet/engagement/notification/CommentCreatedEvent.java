package org.crochet.engagement.notification;

import org.crochet.engagement.comment.Comment;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class CommentCreatedEvent {
    private final Comment comment;
}
