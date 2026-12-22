package com.roomplannerar.backend.common.http

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class IfNoneMatchTest {
    private val etag = "\"abc123\""

    @Test
    fun `app-launch (non-functional) - conditional requests - strong and weak tags match by weak comparison`() {
        IfNoneMatch.matches(etag, etag) shouldBe true
        IfNoneMatch.matches("W/$etag", etag) shouldBe true
        IfNoneMatch.matches("\"x\",W/$etag", etag) shouldBe true
        IfNoneMatch.matches("\"x\" , \"y\"", etag) shouldBe false
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - star matches any current representation`() {
        IfNoneMatch.matches(" * ", etag) shouldBe true
    }

    @Test
    fun `app-launch (non-functional) - conditional requests - missing invalid and overlong values are ignored`() {
        IfNoneMatch.matches(null, etag) shouldBe false
        IfNoneMatch.matches("", etag) shouldBe false
        IfNoneMatch.matches("abc123", etag) shouldBe false
        IfNoneMatch.matches("junk $etag", etag) shouldBe false
        IfNoneMatch.matches("\"x\", $etag junk", etag) shouldBe false
        IfNoneMatch.matches("*, $etag", etag) shouldBe false
        IfNoneMatch.matches("\"${"a".repeat(IfNoneMatch.MAX_LENGTH)}\", $etag", etag) shouldBe false
        IfNoneMatch.sanitize("junk") shouldBe null
        IfNoneMatch.sanitize(etag) shouldBe etag
    }
}
