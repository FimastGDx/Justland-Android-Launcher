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

    // JustLand-hosted Geode loader (built in the geode fork, see build-docker.yml package-justland).
    // latestVersion.txt holds a version code; <GEODE_CDN_BASE>/<code>.geode is the archive for that code
    const val GEODE_CDN_BASE = "https://cdn.justland.fun/geode/geode-sdk"
    const val GEODE_LATEST_VERSION_URL = "$GEODE_CDN_BASE/latestVersion.txt"

    // JustLand mod (fimastgd.justland), updated on the CDN the same way as the loader:
    // latestVersion.txt holds a version code; <JUSTLAND_MOD_CDN_BASE>/<code>.geode is the archive
    const val JUSTLAND_MOD_CDN_BASE = "https://cdn.justland.fun/geode/justlandmod"
    const val JUSTLAND_MOD_LATEST_VERSION_URL = "$JUSTLAND_MOD_CDN_BASE/latestVersion.txt"

    // version code of the copy bundled in assets/mods, used as a fallback when offline
    const val BAKED_JUSTLAND_MOD_VERSION = 1

    // mandatory Node IDs mod (geode.node-ids), updated from the official Geode index
    const val NODE_IDS_MOD_ID = "geode.node-ids"
    const val NODE_IDS_LATEST_VERSION_URL = "https://api.geode-sdk.org/v1/mods/$NODE_IDS_MOD_ID/versions/latest"

    // version of the copy bundled in assets/mods, used as a fallback when offline
    const val BAKED_NODE_IDS_VERSION = "1.25.1"

    // version code compiled into the loader this launcher expects; must match JUSTLAND_VERSION_CODE
    // in the geode fork's build-docker.yml and GEODE_CUSTOM_VERSION_CODE in loader/CMakeLists.txt
    const val BAKED_GEODE_VERSION = 3

    // anything below this version code is blocked from opening the game
    const val SUPPORTED_VERSION_CODE_MIN = 37L

    // anything below this version code shows a warning on the main menu
    const val SUPPORTED_VERSION_CODE_MIN_WARNING = 41L

    // anything above this version code will show a warning when starting the game
    const val SUPPORTED_VERSION_CODE = 43L

    const val SUPPORTED_VERSION_STRING = "2.2.145"
}
