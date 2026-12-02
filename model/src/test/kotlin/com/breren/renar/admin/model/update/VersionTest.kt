/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.148852
+ Revised: 	2026/12/01 11:18:08.148852
*/

/*
 * Semver parsing and precedence, and the offer decision.
 */
package com.breren.renar.admin.model.update

import net.jqwik.api.ForAll
import net.jqwik.api.Property
import net.jqwik.api.constraints.IntRange
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant

class VersionTest {
    @Test
    fun `parses with or without v, with pre-release and build`() {
        assertEquals(Version(1, 2, 3), Version.parse("v1.2.3"))
        assertEquals(Version(1, 2, 3, listOf("rc", "1")), Version.parse("1.2.3-rc.1+build.5"))
        assertEquals("1.2.3-rc.1", Version.parse("1.2.3-rc.1+x")?.toString())
    }

    @ParameterizedTest
    @ValueSource(
        strings = ["", "1", "1.2", "1.2.3.4", "01.2.3", "1.2.3-", "1.2.3-01", "a.b.c", "1.2.3-rc..1", "1.2.3+"],
    )
    fun `refuses what isn't semver`(text: String) {
        assertNull(Version.parse(text))
    }

    @Test
    fun `precedence follows semver`() {
        val ordered =
            listOf(
                "1.0.0-alpha",
                "1.0.0-alpha.1",
                "1.0.0-alpha.beta",
                "1.0.0-beta",
                "1.0.0-beta.2",
                "1.0.0-beta.11",
                "1.0.0-rc.1",
                "1.0.0",
                "1.0.1",
                "1.1.0",
                "2.0.0",
            ).map { Version.parse(it)!! }

        assertEquals(ordered, ordered.shuffled().sorted())
    }

    @Test
    fun `build metadata doesn't change precedence`() {
        assertEquals(0, Version.parse("1.0.0+a")!!.compareTo(Version.parse("1.0.0+b")!!))
    }

    @Property
    fun `a release is newer than its own pre-releases`(
        @ForAll @IntRange(max = 999) major: Int,
        @ForAll @IntRange(max = 999) minor: Int,
        @ForAll @IntRange(max = 999) patch: Int,
    ) {
        val release = Version(major.toLong(), minor.toLong(), patch.toLong())
        assertTrue(release > release.copy(preRelease = listOf("rc", "1")))
        assertTrue(release.copy(patch = release.patch + 1) > release)
        assertEquals(release, Version.parse(release.toString()))
    }
}

class UpdateDecisionTest {
    private val now = Instant.parse("2026-12-01T10:00:00Z")
    private val current = Version(1, 2, 0)

    private fun offer(version: String) =
        ReleaseOffer(
            Version.parse(version)!!,
            "GitHub",
            "https://a",
            "https://a/x.apk",
            "https://a/x.b3",
            "https://a/x.minisig",
        )

    @Test
    fun `a newer version is offered`() {
        assertEquals(
            UpdateStatus.Available(offer("1.3.0"), now),
            UpdateDecision.decide(current, offer("1.3.0"), null, now),
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["1.2.0", "1.1.9", "0.9.0"])
    fun `the same or an older version is never offered`(version: String) {
        assertEquals(UpdateStatus.UpToDate(now), UpdateDecision.decide(current, offer(version), null, now))
    }

    @Test
    fun `no release means up to date`() {
        assertEquals(UpdateStatus.UpToDate(now), UpdateDecision.decide(current, null, null, now))
    }

    @Test
    fun `a pre-release is offered only to a pre-release`() {
        assertEquals(UpdateStatus.UpToDate(now), UpdateDecision.decide(current, offer("1.3.0-rc.1"), null, now))
        assertEquals(
            UpdateStatus.Available(offer("1.3.0-rc.2"), now),
            UpdateDecision.decide(Version.parse("1.3.0-rc.1")!!, offer("1.3.0-rc.2"), null, now),
        )
    }

    @Test
    fun `a skipped version stays quiet until a newer one`() {
        val skipped = Version(1, 3, 0)

        assertEquals(UpdateStatus.Skipped(skipped, now), UpdateDecision.decide(current, offer("1.3.0"), skipped, now))
        assertEquals(
            UpdateStatus.Available(offer("1.3.1"), now),
            UpdateDecision.decide(current, offer("1.3.1"), skipped, now),
        )
    }

    @Test
    fun `the asset name is the release name`() {
        assertEquals("renar-admin-1.3.0-android-universal-portable.apk", offer("1.3.0").assetName)
    }
}
