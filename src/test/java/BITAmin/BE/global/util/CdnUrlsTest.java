package BITAmin.BE.global.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CdnUrlsTest {

    @Test
    void rewritesBothS3UrlForms() {
        CdnUrls cdn = new CdnUrls("https://cdn.example.net/", "bitamin-bucket");
        assertThat(cdn.rewrite("https://bitamin-bucket.s3.amazonaws.com/profile/1/a b.png"))
                .isEqualTo("https://cdn.example.net/profile/1/a b.png");
        assertThat(cdn.rewrite("https://bitamin-bucket.s3.ap-northeast-2.amazonaws.com/pdf/x.pdf"))
                .isEqualTo("https://cdn.example.net/pdf/x.pdf");
    }

    @Test
    void leavesOtherUrlsAndNull() {
        CdnUrls cdn = new CdnUrls("https://cdn.example.net", "bitamin-bucket");
        assertThat(cdn.rewrite("https://other.com/a.png")).isEqualTo("https://other.com/a.png");
        assertThat(cdn.rewrite(null)).isNull();
    }

    @Test
    void disabledWhenBaseUrlBlank() {
        CdnUrls cdn = new CdnUrls("", "bitamin-bucket");
        String url = "https://bitamin-bucket.s3.amazonaws.com/profile/1/a.png";
        assertThat(cdn.rewrite(url)).isEqualTo(url);
    }
}
