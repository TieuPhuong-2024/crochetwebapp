package org.crochet.common.mapper;

import java.util.Collection;
import java.util.List;

public interface AbstractMapper<Entity, Response> {
    Response toResponse(Entity entity);

    Entity toEntity(Response response);

    List<Response> toResponses(Collection<Entity> entities);

    List<Entity> toEntities(Collection<Response> responses);
}
