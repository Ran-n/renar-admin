/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.213232
+ Revised: 	2026/12/08 23:39:41.830325
*/

/*
 * Where releases are published and how their latest-release answers read
 * (the in-app updater rule): GitHub's `releases/latest` and GitLab's
 * `releases/permalink/latest`, asked at the same time by Updater.kt. Each
 * answer gives the version (`tag_name`, with or without a leading `v`), the
 * release page and its files; an offer needs the APK, its `.b3` and its
 * `.minisig`. The HTTP part is :platform's (ForgeUpdateSource).
 */
package com.breren.renar.admin.model.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** How a forge's answer is laid out. */
enum class ForgeFormat { GITHUB, GITLAB }

/** One place releases are published: its name (shown in failures), the latest-release URL and its format. */
data class Forge(
    val name: String,
    val latestUrl: String,
    val format: ForgeFormat,
) {
    /** The Accept header the forge's API documents. */
    val accept: String
        get() = if (format == ForgeFormat.GITHUB) "application/vnd.github+json" else "application/json"
}

/** The project's forges, GitHub first (it wins a tie). */
object Forges {
    const val OWNER_REPO = "Ran-n/renar-admin"

    val GITHUB = Forge("GitHub", "https://api.github.com/repos/$OWNER_REPO/releases/latest", ForgeFormat.GITHUB)

    val GITLAB =
        Forge(
            "GitLab",
            "https://gitlab.com/api/v4/projects/${OWNER_REPO.replace("/", "%2F")}/releases/permalink/latest",
            ForgeFormat.GITLAB,
        )

    val DEFAULT: List<Forge> = listOf(GITHUB, GITLAB)
}

/** A release a forge offers, with its files' URLs. */
data class ReleaseOffer(
    val version: Version,
    val source: String,
    val page: String,
    val apkUrl: String,
    val checksumUrl: String,
    val signatureUrl: String,
) {
    /** The name the APK is published and signed under. */
    val assetName: String
        get() = ReleaseTarget.assetName(version.toString())
}

/** A latest-release answer that can't be read; [message] names the field. */
class OfferException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * A forge's latest release: its [version], and its [offer] when it has a complete build (the APK, its
 * `.b3` and its `.minisig`); a newer version without one is the check's NoBuild.
 */
data class ForgeRelease(
    val version: Version,
    val offer: ReleaseOffer?,
)

/** Reads the forges' latest-release JSON. */
object ReleaseOfferReader {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class GitHubAsset(
        val name: String? = null,
        @SerialName("browser_download_url") val url: String? = null,
    )

    @Serializable
    private data class GitHubRelease(
        @SerialName("tag_name") val tag: String? = null,
        @SerialName("html_url") val page: String? = null,
        val assets: List<GitHubAsset>? = null,
    )

    @Serializable
    private data class GitLabLink(
        val name: String? = null,
        val url: String? = null,
        @SerialName("direct_asset_url") val directUrl: String? = null,
    )

    @Serializable
    private data class GitLabAssets(
        val links: List<GitLabLink>? = null,
    )

    @Serializable
    private data class GitLabPageLinks(
        val self: String? = null,
    )

    @Serializable
    private data class GitLabRelease(
        @SerialName("tag_name") val tag: String? = null,
        val assets: GitLabAssets? = null,
        @SerialName("_links") val links: GitLabPageLinks? = null,
    )

    /** What one answer holds: the version, the page and the files by name. */
    private class Release(
        val tag: String,
        val page: String,
        val files: Map<String, String>,
    )

    /** The offer in [forge]'s answer [body], or null when the release has no complete build (see [release]). */
    fun read(
        forge: Forge,
        body: String,
    ): ReleaseOffer? = release(forge, body).offer

    /**
     * The release in [forge]'s answer [body]: its version, and its offer, null when the release
     * has no complete build for this app (the APK, its `.b3` or its `.minisig` is missing).
     * [OfferException] says what is wrong with an unreadable answer.
     */
    fun release(
        forge: Forge,
        body: String,
    ): ForgeRelease {
        val release = if (forge.format == ForgeFormat.GITHUB) gitHub(body) else gitLab(body)
        val version =
            Version.parse(release.tag.removePrefix("v"))
                ?: throw OfferException("tag_name isn't a version: ${release.tag}")
        val asset = ReleaseTarget.assetName(version.toString())
        val names = listOf(asset, ReleaseTarget.checksumName(asset), ReleaseTarget.signatureName(asset))
        val urls = names.mapNotNull(release.files::get).takeIf { it.size == names.size }
        val offer =
            urls?.let { (apk, checksum, signature) ->
                ReleaseOffer(version, forge.name, release.page, apk, checksum, signature)
            }
        return ForgeRelease(version, offer)
    }

    private fun gitHub(body: String): Release {
        val answer = decode(body, GitHubRelease.serializer())
        val files =
            required(answer.assets, "assets").associate {
                required(it.name, "assets[].name") to required(it.url, "assets[].browser_download_url")
            }
        return Release(required(answer.tag, "tag_name"), required(answer.page, "html_url"), files)
    }

    private fun gitLab(body: String): Release {
        val answer = decode(body, GitLabRelease.serializer())
        val links = required(required(answer.assets, "assets").links, "assets.links")
        val files =
            links.associate { link ->
                required(link.name, "assets.links[].name") to required(link.directUrl ?: link.url, "assets.links[].url")
            }
        return Release(required(answer.tag, "tag_name"), required(answer.links?.self, "_links.self"), files)
    }

    private fun <T> decode(
        body: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): T =
        try {
            json.decodeFromString(serializer, body)
        } catch (error: SerializationException) {
            throw OfferException("the answer isn't the expected JSON: ${error.message}", error)
        } catch (error: IllegalArgumentException) {
            throw OfferException("the answer isn't the expected JSON: ${error.message}", error)
        }

    private fun <T> required(
        value: T?,
        field: String,
    ): T = value ?: throw OfferException("missing field: $field")
}
