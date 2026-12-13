package org.crochet.media.service;

import org.crochet.common.exception.BadRequestException;
import org.crochet.media.util.UploadReferenceParser;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.*;
import static org.crochet.media.service.UploadTestSupport.*;

class UploadReferenceParserTest {
    @Test
    void spacesPreserveExistingEscapesAndDoNotRelaxCdnChecks() {
        var parser = new UploadReferenceParser(properties());
        assertThat(parser.managedKey("//cdn.example.test/a b+c%20d%2520.jpg?x=two words#preview"))
                .contains("a b+c d%20.jpg");
        assertThatThrownBy(() -> parser.managedKey(CDN + " /a b.jpg"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> parser.managedKey(CDN + "/x y/%2e%2e/a.jpg"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> parser.managedKey(CDN + "/production/a b.jpg"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void matchesOnlyConfiguredCdnBoundaryAndDecodesEscapes() {
        var parser = new UploadReferenceParser(properties());
        assertThat(parser.managedKey("//cdn.example.test/" + KEY)).contains(KEY);
        assertThat(parser.managedKey("https:\\u002f\\u002fcdn.example.test/" + KEY)).contains(KEY);
        assertThat(parser.managedKey(CDN + "/" + KEY.replace("development", "%64evelopment") + "?a=1&amp;b=2#x"))
                .contains(KEY);
        assertThat(parser.managedKey("https://cdn.example.test.evil.test/" + KEY)).isEmpty();
        assertThat(parser.managedKey("https://external.example.test/" + KEY)).isEmpty();
    }

    @Test
    void cdnSubpathRequiresBoundaryAndOtherEnvironmentIsRejectedAfterDecoding() {
        var properties = properties();
        properties.setCdnUrl(CDN + "/assets/");
        var parser = new UploadReferenceParser(properties);
        assertThat(parser.managedKey(CDN + "/assets/" + KEY)).contains(KEY);
        assertThat(parser.managedKey(CDN + "/assets-other/" + KEY)).isEmpty();
        assertThatThrownBy(() -> parser.managedKey(CDN + "/assets/%70roduction/blogs/images/file.png"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void rejectsTraversalButPreservesLegacyDisplayNamesAndUrls() {
        var parser = new UploadReferenceParser(properties());
        assertThatThrownBy(() -> parser.managedKey(CDN + "/development/%2e%2e/production/a.png"))
                .isInstanceOf(BadRequestException.class);
        assertThat(parser.fileKey("100% handmade.png")).isEqualTo("100% handmade.png");
        assertThat(parser.managedKey("https://firebasestorage.googleapis.com/v0/b/old/o/a%2Fb.png?alt=media")).isEmpty();
        assertThat(parser.managedKey(CDN + "/old-folder/legacy.png")).contains("old-folder/legacy.png");
    }

    @Test
    void failsClosedWhenABrowserEquivalentFormResolvesToAManagedObject() {
        var parser = new UploadReferenceParser(properties());
        assertThatThrownBy(() -> parser.managedKey("https://%63dn.example.test/" + KEY))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> parser.managedKey("https://user@%63dn.example.test/" + KEY))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> parser.managedKey(CDN + "/x/../" + KEY))
                .isInstanceOf(BadRequestException.class);
        assertThat(parser.managedKey("https://%65xternal.example.test/" + KEY)).isEmpty();
        var subpath = properties();
        subpath.setCdnUrl(CDN + "/assets/");
        assertThat(new UploadReferenceParser(subpath).managedKey(CDN + "/x/../other.png")).isEmpty();
    }

    @Test
    void decodesOnlyEnvironmentPrefixedFileNames() {
        var parser = new UploadReferenceParser(properties());
        assertThat(parser.fileKey(KEY.replace("/", "%2F"))).isEqualTo(KEY);
        assertThat(parser.fileKey("production 100% cotton.png")).isEqualTo("production 100% cotton.png");
        assertThat(parser.fileKey("development%20dress 100%.png")).isEqualTo("development%20dress 100%.png");
        assertThatThrownBy(() -> parser.fileKey(
                KEY.replace("development", "production").replace("/", "%2F")))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void matchesLocalHttpCdnPortAndDefaultPort80() {
        var explicitPortProps = properties();
        explicitPortProps.setCdnUrl("http://localhost:9000/crochet-local");
        var explicitPortParser = new UploadReferenceParser(explicitPortProps);
        assertThat(explicitPortParser.managedKey("http://localhost:9000/crochet-local/" + KEY)).contains(KEY);
        assertThat(explicitPortParser.managedKey("http://localhost:9001/crochet-local/" + KEY)).isEmpty();
        assertThat(explicitPortParser.managedKey("https://localhost:9000/crochet-local/" + KEY)).isEmpty();

        var defaultPortProps = properties();
        defaultPortProps.setCdnUrl("http://localhost/crochet-local");
        var defaultPortParser = new UploadReferenceParser(defaultPortProps);
        assertThat(defaultPortParser.managedKey("http://localhost:80/crochet-local/" + KEY)).contains(KEY);
        assertThat(defaultPortParser.managedKey("http://localhost:443/crochet-local/" + KEY)).isEmpty();
    }
}
