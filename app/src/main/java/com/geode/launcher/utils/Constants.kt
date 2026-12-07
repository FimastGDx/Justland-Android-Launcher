package com.geode.launcher.utils

import android.annotation.SuppressLint

object Constants {
    const val PACKAGE_NAME = "fun.jstland.justlandgdps"

    const val COCOS_LIB_NAME = "cocos2dcpp"
    const val FMOD_LIB_NAME = "fmod"
    const val LAUNCHER_FIX_LIB_NAME = "launcherfix"

    // the game's data path is hardcoded into its binary, so this must match the game's package name
    @SuppressLint("SdCardPath")
    const val GJ_DATA_DIR = "/data/data/${PACKAGE_NAME}"

    // false: the upstream launcher's self-update would replace this build with the official APK
    const val LAUNCHER_UPDATES_ENABLED = false

    // official JustLand GDPS client, offered when it's not installed
    const val CLIENT_DOWNLOAD_URL = "https://cdn.justland.fun/justland-gdps-2.2091.apk"

    // anything below this version code is blocked from opening the game
    const val SUPPORTED_VERSION_CODE_MIN = 37L

    // anything below this version code shows a warning on the main menu
    const val SUPPORTED_VERSION_CODE_MIN_WARNING = 41L

    // anything above this version code will show a warning when starting the game
    const val SUPPORTED_VERSION_CODE = 43L

    const val SUPPORTED_VERSION_STRING = "2.2.145"
}
