/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.358865
+ Revised: 	2026/12/08 19:47:40.672741
*/

/*
 * The release public keys built into the app. The first signs every
 * release; the second is the backup, kept only in the owner's KeePass for
 * a key rotation. The app accepts a release signed by either, so the backup
 * can sign the release that brings a new signing key. README "Check that a
 * download is genuine" lists both in minisign's form, and SignToolTest
 * (tools/sign) keeps the README and this list equal.
 */
package com.breren.renar.admin.model.update.signature

/** The trusted release keys, signing key first. */
object ReleaseKeys {
    val BUILT_IN: List<ReleaseKey> =
        listOf(
            ReleaseKey.fromHex(SIGNING_KEY_HEX),
            ReleaseKey.fromHex(BACKUP_KEY_HEX),
        )
}

private const val SIGNING_KEY_HEX = "2bb281615d969a138af320f969b14e63bb2308cc396609a3dfec1882d6acded6"
private const val BACKUP_KEY_HEX = "74b027b52e5e036cd4d642495e285df4858333ecd6b47628368b81216b5f6bf8"
