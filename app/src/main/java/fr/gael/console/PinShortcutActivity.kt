package fr.gael.console

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast

/**
 * Quand une appli (ex. Moonlight > « Créer un raccourci ») demande d'ajouter un raccourci
 * à l'écran d'accueil, Android le demande au launcher : on accepte et le jeu apparaît en tuile.
 */
class PinShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            val la = getSystemService(LauncherApps::class.java)
            val request = la.getPinItemRequest(intent)
            if (request != null && request.isValid && request.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                request.accept()
                val label = request.shortcutInfo?.shortLabel ?: "Raccourci"
                Toast.makeText(this, "« $label » ajouté à Console", Toast.LENGTH_SHORT).show()
            }
        }
        finish()
    }
}
