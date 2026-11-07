package com.cutcalculator.persistenza

import java.io.IOException
import java.io.UncheckedIOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

/**
 * La cartella dei dati (magazzino, ordini, impostazioni, calcoli), tenuta **fuori** dall'app: così
 * sopravvive a una disinstallazione e reinstallazione, e reinstallando si ritrova tutto com'era.
 *
 * Desktop e Android scelgono ciascuno la propria (vedi [desktop] e il ViewModel Android); qui c'è
 * quel che hanno in comune, cioè il **trasloco** dalla vecchia cartella interna all'app.
 */
object CartellaDati {

    /**
     * Windows: `%APPDATA%\CutCalculator`. Fuori da Windows (sviluppo su Linux o Mac) una cartella
     * nella home dell'utente, che sopravvive comunque all'app.
     */
    @JvmStatic
    fun desktop(): Path = System.getenv("APPDATA")?.let { Paths.get(it, NOME) }
        ?: Paths.get(System.getProperty("user.home"), NOME)

    /**
     * Restituisce [cartella], dopo averci copiato i file della [vecchia] se questo è il primo avvio
     * con la cartella nuova: chi aggiorna l'app non deve ritrovarsi il magazzino vuoto.
     *
     * Si **copia** e non si sposta: la vecchia resta dov'era, così un trasloco andato storto non
     * cancella niente. La copia passa da una cartella temporanea rinominata solo alla fine: se l'app
     * muore a metà, al giro dopo la cartella nuova non esiste ancora e il trasloco riparte da capo,
     * invece di accontentarsi di metà dei file.
     */
    @JvmStatic
    fun prepara(cartella: Path, vecchia: Path): Path {
        if (Files.exists(cartella) || !Files.isDirectory(vecchia)) {
            return cartella
        }
        val temporanea = cartella.resolveSibling("${cartella.fileName}.trasloco")
        try {
            Files.createDirectories(temporanea)
            Files.list(vecchia).use { file ->
                file.filter { Files.isRegularFile(it) }.forEach {
                    Files.copy(it, temporanea.resolve(it.fileName), StandardCopyOption.REPLACE_EXISTING)
                }
            }
            Files.move(temporanea, cartella)
        } catch (trasloco: IOException) {
            throw UncheckedIOException("Impossibile copiare i dati da $vecchia a $cartella", trasloco)
        }
        return cartella
    }

    private const val NOME = "CutCalculator"
}
