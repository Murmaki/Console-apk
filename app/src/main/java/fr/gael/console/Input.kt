package fr.gael.console

import android.content.Context
import android.view.KeyEvent

/** Toutes les actions que l'interface comprend. */
enum class Action(val label: String, val remappable: Boolean) {
    CONFIRM("Valider / Lancer", true),
    BACK("Retour", true),
    DETAILS("Détails", true),
    QUICK_MENU("Menu rapide", true),
    PREV_TAB("Onglet précédent", true),
    NEXT_TAB("Onglet suivant", true),
    SETTINGS("Paramètres", true),
    LEFT("Gauche", false),
    RIGHT("Droite", false),
    UP("Haut", false),
    DOWN("Bas", false),
}

/** Association bouton de manette -> action, enregistrée dans les préférences. */
class ButtonMap(context: Context) {
    private val prefs = context.getSharedPreferences("buttons", Context.MODE_PRIVATE)

    private val defaults = mapOf(
        Action.CONFIRM to KeyEvent.KEYCODE_BUTTON_A,
        Action.BACK to KeyEvent.KEYCODE_BUTTON_B,
        Action.DETAILS to KeyEvent.KEYCODE_BUTTON_X,
        Action.QUICK_MENU to KeyEvent.KEYCODE_BUTTON_Y,
        Action.PREV_TAB to KeyEvent.KEYCODE_BUTTON_L1,
        Action.NEXT_TAB to KeyEvent.KEYCODE_BUTTON_R1,
        Action.SETTINGS to KeyEvent.KEYCODE_BUTTON_START,
    )

    fun keyFor(action: Action): Int =
        prefs.getInt("map_" + action.name, defaults[action] ?: KeyEvent.KEYCODE_UNKNOWN)

    fun assign(action: Action, keyCode: Int) {
        val edit = prefs.edit()
        // Si le bouton était déjà utilisé ailleurs, on échange les deux.
        val old = keyFor(action)
        Action.entries.filter { it.remappable && it != action && keyFor(it) == keyCode }
            .forEach { edit.putInt("map_" + it.name, old) }
        edit.putInt("map_" + action.name, keyCode)
        edit.apply()
    }

    fun reset() {
        prefs.edit().clear().apply()
    }

    /** Traduit un code de touche en action (manette, croix directionnelle, clavier). */
    fun actionFor(keyCode: Int): Action? {
        Action.entries.filter { it.remappable }.forEach {
            if (keyFor(it) == keyCode) return it
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Action.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Action.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> Action.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Action.DOWN
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> Action.CONFIRM
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> Action.BACK
            KeyEvent.KEYCODE_MENU -> Action.QUICK_MENU
            else -> null
        }
    }

    companion object {
        fun keyName(keyCode: Int): String =
            KeyEvent.keyCodeToString(keyCode)
                .removePrefix("KEYCODE_BUTTON_")
                .removePrefix("KEYCODE_")
                .replace('_', ' ')
    }
}
