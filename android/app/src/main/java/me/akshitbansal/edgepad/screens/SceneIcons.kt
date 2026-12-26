package me.akshitbansal.edgepad.screens

import me.akshitbansal.edgepad.R

/**
 * The icons a scene chip can wear in place of its play button. [key] is what is stored, so it never changes;
 * [label] is the icon's spoken name.
 */
internal enum class SceneIcon(
    val key: String,
    val icon: Int,
    val label: Int,
) {
    LAPTOP("laptop", R.drawable.ic_laptop, R.string.guide_art_laptop),
    CODE("code", R.drawable.ic_set_code, R.string.scene_icon_code),
    GAMEPAD("gamepad", R.drawable.ic_set_gamepad, R.string.controls_gamepad),
    MUSIC("music", R.drawable.ic_music, R.string.scene_icon_music),
    MEDIA("media", R.drawable.ic_set_transport, R.string.guide_art_media),
    CAMERA("camera", R.drawable.ic_set_camera, R.string.scene_icon_camera),
    PRESENTER("presenter", R.drawable.ic_set_presenter, R.string.controls_presenter),
    BROWSER("web", R.drawable.ic_set_globe, R.string.auto_kind_browser),
    MAIL("mail", R.drawable.ic_set_mail, R.string.scene_icon_mail),
    NOTIFICATIONS("bell", R.drawable.ic_set_bell, R.string.action_notifications),
    DAY("day", R.drawable.ic_set_sun, R.string.scene_icon_day),
    NIGHT("night", R.drawable.ic_set_moon, R.string.theme_dark),
    KEYBOARD("keyboard", R.drawable.ic_set_keyboard, R.string.controls_keyboard),
    AI("ai", R.drawable.ic_set_ai_usage, R.string.dev_ai),
    IMAGE("image", R.drawable.ic_set_image, R.string.background_image),
    SHAPES("shapes", R.drawable.ic_set_shapes, R.string.shapes_title),
    ;

    companion object {
        /** The icon stored as [key], or null, the play button, for none or one this version does not know. */
        fun of(key: String?): SceneIcon? = entries.firstOrNull { it.key == key }
    }
}

/**
 * The icon chosen for each scene, kept per laptop and scene name. The three functions are SharedPreferences' in the
 * app and a map's in tests; [put] with null removes.
 */
class SceneIconStore(
    private val get: (String) -> String?,
    private val put: (String, String?) -> Unit,
    private val keys: () -> Set<String>,
) {
    /** The stored key, or null for the play button. */
    fun of(
        laptop: String,
        scene: String,
    ): String? = get(prefix(laptop) + scene)

    /** Null puts the play button back and keeps nothing. */
    fun set(
        laptop: String,
        scene: String,
        icon: String?,
    ) = put(prefix(laptop) + scene, icon)

    /** Everything kept for [laptop], which is being forgotten. */
    fun forget(laptop: String) {
        keys().filter { it.startsWith(prefix(laptop)) }.forEach { put(it, null) }
    }

    // A laptop's key is a Bluetooth address or "net:" and hex, so '|' ends it.
    private fun prefix(laptop: String) = "sceneIcon.$laptop|"
}
