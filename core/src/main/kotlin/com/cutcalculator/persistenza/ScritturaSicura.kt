package com.cutcalculator.persistenza

import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Scrittura dei file dati **a prova di spegnimento brusco**: tutti gli archivi salvano da qui.
 *
 * ⚠️ `Files.write` svuota il file e poi lo riempie, e Windows tiene i byte in memoria per un po'
 * prima di portarli su disco: se il PC si spegne in quel momento il file resta vuoto, a metà o pieno
 * di zeri — e un file illeggibile all'avvio impediva all'app di partire. Qui si scrive un temporaneo
 * accanto, lo si forza su disco e solo allora prende il posto dell'originale, in un colpo solo: dopo
 * uno spegnimento resta il file vecchio o quello nuovo, mai uno rovinato.
 */
internal fun scriviSicuro(file: Path, righe: List<String>) {
    // Stesso risultato di Files.write(file, righe, UTF_8): ogni riga chiusa dal separatore di sistema.
    scriviSicuro(file, righe.joinToString("") { it + System.lineSeparator() })
}

/** Come l'altra, per chi ha già il testo intero (le impostazioni, scritte da `Properties`). */
internal fun scriviSicuro(file: Path, testo: String) {
    file.parent?.let { Files.createDirectories(it) }
    val temporaneo = file.resolveSibling("${file.fileName}.tmp")
    FileOutputStream(temporaneo.toFile()).use {
        it.write(testo.toByteArray(StandardCharsets.UTF_8))
        it.fd.sync()   // senza, la sostituzione può arrivare su disco prima dei dati
    }
    Files.move(temporaneo, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
}
