/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.245825
+ Revised: 	2026/12/01 11:18:07.245825
*/

/*
 * Which build this is and what its release files are called. The one
 * definition of the asset name: the updater uses it, and the release script
 * asks the signing tool (`renar-admin-sign asset-name`) instead of spelling
 * it out, so the two can't drift.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.logging.Logger

/** The app's release names. */
object ReleaseTarget {
    const val APP = "renar-admin"
    const val APP_NAME = "renar admin"

    /** The one Android target: a universal APK. */
    const val ANDROID_UNIVERSAL = "android-universal"

    /** Every target a release build may carry. */
    val SUPPORTED: Set<String> = setOf(ANDROID_UNIVERSAL)

    /** `renar-admin-<version>-android-universal-portable.apk`; the APK is its own installer, the only form. */
    fun assetName(version: String): String = "$APP-$version-$ANDROID_UNIVERSAL-portable.apk"

    fun checksumName(asset: String): String = "$asset.b3"

    fun signatureName(asset: String): String = "$asset.minisig"
}

/** A release build for a target, or a build from source (which never updates itself). */
sealed interface BuildKind {
    data class Release(
        val target: String,
    ) : BuildKind

    data object Source : BuildKind

    companion object {
        /**
         * The kind for the target compiled in (`RENAR_ADMIN_RELEASE_TARGET`, empty when
         * unset). An unknown target is logged and treated as a build from source.
         */
        fun of(
            compiledTarget: String,
            log: Logger,
        ): BuildKind =
            when {
                compiledTarget.isEmpty() -> Source
                compiledTarget in ReleaseTarget.SUPPORTED -> Release(compiledTarget)
                else -> Source.also { log.warn("unknown_release_target", "target" to compiledTarget) }
            }
    }
}
