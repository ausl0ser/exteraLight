/*
 * This is the source code of exteraLight for Android.
 *
 * Licensed under the GNU GPL v. 3 or later.
 */

package com.exteragram.messenger.exteralight

import org.telegram.messenger.BuildConfig

object ExteraLightVersion {
    @JvmField
    val VERSION: String = BuildConfig.EXTERA_LIGHT_VERSION

    @JvmField
    val CODENAME: String = BuildConfig.EXTERA_LIGHT_CODENAME

    @JvmStatic
    fun fullLabel(): String = "$VERSION $CODENAME"

    @JvmStatic
    fun shortLabel(): String = "v$VERSION $CODENAME"

    @JvmStatic
    fun pillLabel(): String = "v$VERSION $CODENAME · ${BuildConfig.BUILD_VERSION_STRING}"
}
