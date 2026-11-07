package com.cutcalculator.android

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * Il cancello davanti all'app: mostra [contenuto] solo quando c'è l'accesso alla cartella
 * `Documenti/CutCalculator`, dove stanno i dati perché sopravvivano a una disinstallazione.
 *
 * Il ViewModel nasce **dentro** [contenuto], quindi non tocca il disco prima che il permesso ci sia.
 * Va chiesto al primo avvio e di nuovo dopo ogni reinstallazione: i permessi se ne vanno con l'app,
 * i file no.
 *
 * Da Android 11 serve "Accesso a tutti i file", che si concede solo dalle Impostazioni di sistema;
 * prima basta il permesso di scrittura classico, con la sua finestrella.
 */
@Composable
fun SchermataAccessoFile(contenuto: @Composable () -> Unit) {
    val contesto = LocalContext.current
    var concesso by remember { mutableStateOf(contesto.haAccessoFile()) }
    // Dalle Impostazioni non torna un esito utile: al rientro si guarda di nuovo com'e' messo.
    val impostazioni = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { concesso = contesto.haAccessoFile() }
    val permesso = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concesso = it }

    if (concesso) {
        contenuto()
        return
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Text(
            "CutCalculator salva magazzino e ordini in Documenti/CutCalculator, cosi' restano anche " +
                    "se disinstalli e reinstalli l'app. Per leggerli e scriverli serve l'accesso ai file."
        )
        Button(onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                impostazioni.launch(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${contesto.packageName}")
                    )
                )
            } else {
                permesso.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }) {
            Text("Concedi l'accesso")
        }
    }
}

private fun Context.haAccessoFile(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
    }
