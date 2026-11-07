package com.cutcalculator.aggiornamento

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Una release più nuova di quella installata: la sua versione e il file da scaricare. */
data class Aggiornamento(val versione: String, val indirizzo: String)

/**
 * Gli aggiornamenti arrivano dalle release GitHub, le stesse da cui si scaricano zip Windows e APK:
 * qui c'è la parte comune (chiedere l'ultima release, confrontare le versioni, scaricare il file),
 * mentre installarlo è affare di ciascuna piattaforma.
 *
 * Usa `HttpURLConnection` e non `java.net.http`: quello su Android non esiste.
 */
object Aggiornamenti {

    private const val ULTIMA_RELEASE = "https://api.github.com/repos/smakkia/CutCalculator/releases/latest"

    /**
     * L'ultima release, se è più nuova di [installata] e allega un file che finisce per [suffisso]
     * (`-windows-x64.zip`, `-android.apk`); altrimenti `null`.
     *
     * @throws IOException se GitHub non risponde: senza rete si riprova al prossimo avvio
     */
    @JvmStatic
    @Throws(IOException::class)
    fun cerca(installata: String, suffisso: String): Aggiornamento? {
        val connessione = apri(ULTIMA_RELEASE)
        connessione.setRequestProperty("Accept", "application/vnd.github+json")
        val json = connessione.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        return daRelease(json, installata, suffisso)
    }

    /**
     * Scarica [indirizzo] in [destinazione]. ⚠️ Controlla la lunghezza dichiarata: un download
     * troncato installerebbe un'app rotta, e non sempre la connessione caduta lancia un'eccezione.
     */
    @JvmStatic
    @Throws(IOException::class)
    fun scarica(indirizzo: String, destinazione: Path) {
        val connessione = apri(indirizzo)
        val scaricati = connessione.inputStream.use {
            Files.copy(it, destinazione, StandardCopyOption.REPLACE_EXISTING)
        }
        val attesi = connessione.contentLengthLong
        if (attesi >= 0 && scaricati != attesi) {
            throw IOException("Download interrotto: $scaricati byte su $attesi")
        }
    }

    // Niente libreria JSON per due campi: le espressioni bastano, e il core resta senza dipendenze.
    internal fun daRelease(json: String, installata: String, suffisso: String): Aggiornamento? {
        val versione = Regex(""""tag_name"\s*:\s*"v?([^"]+)"""").find(json)?.groupValues?.get(1)
            ?: return null
        if (!piuNuova(versione, installata)) return null
        val indirizzo = Regex(""""browser_download_url"\s*:\s*"([^"]+)"""").findAll(json)
            .map { it.groupValues[1] }
            .firstOrNull { it.endsWith(suffisso) }
            ?: return null
        return Aggiornamento(versione, indirizzo)
    }

    /** Confronto numero per numero: come stringhe "0.10.0" verrebbe prima di "0.9.0". */
    internal fun piuNuova(candidata: String, installata: String): Boolean {
        val a = candidata.split('.').map { it.toIntOrNull() ?: 0 }
        val b = installata.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val confronto = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (confronto != 0) return confronto > 0
        }
        return false
    }

    private fun apri(indirizzo: String): HttpURLConnection =
        (URI(indirizzo).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
        }
}
