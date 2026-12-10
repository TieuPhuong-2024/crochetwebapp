package org.crochet.content.home;


import java.util.concurrent.CompletableFuture;

public interface HomeService {
    CompletableFuture<HomeResponse> getHomesAsync();
}
