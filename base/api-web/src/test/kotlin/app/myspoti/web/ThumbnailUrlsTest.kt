package app.myspoti.web

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ThumbnailUrlsTest {
    @Test fun `small google cover requests the full rendition and preserves format crop and query`() {
        assertEquals("https://yt3.googleusercontent.com/cover=w1200-h1200-l90-rj?authuser=0#art",
            ThumbnailUrls.google("https://yt3.googleusercontent.com/cover=w120-h120-l90-rj?authuser=0#art", 1200))
        assertEquals("https://lh3.googleusercontent.com/cover=s1000-c-k-no-rj",
            ThumbnailUrls.google("https://lh3.googleusercontent.com/cover=s192-c-k-no-rj", 1000))
    }

    @Test fun `rectangular thumbnails retain aspect ratio and larger images are never reduced`() {
        assertEquals("https://lh3.ggpht.com/cover=w1200-h675-p-rw",
            ThumbnailUrls.google("https://lh3.ggpht.com/cover=w640-h360-p-rw", 1200))
        val large = "https://yt3.googleusercontent.com/cover=w1600-h1600-l90-rj"
        assertEquals(large, ThumbnailUrls.google(large, 1200))
    }

    @Test fun `unknown endpoints signed youtube video images and malformed urls stay unchanged`() {
        for (url in listOf("https://i.ytimg.com/vi/video/default.jpg", "https://i.scdn.co/image/cover",
            "https://yt3.googleusercontent.com.evil.invalid/cover=w120-h120", "https://example.org/cover=w120-h120",
            "https://yt3.googleusercontent.com/cover-without-size", "https://yt3.googleusercontent.com/cover=w0-h0",
            "https://user@yt3.googleusercontent.com/cover=w120-h120", "https://yt3.googleusercontent.com/bad%encoding=w120-h120", "")) {
            assertEquals(url, ThumbnailUrls.google(url, 1200))
        }
    }
}
