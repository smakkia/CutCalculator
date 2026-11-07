package com.cutcalculator.gui;

import com.cutcalculator.aggiornamento.Aggiornamenti;
import com.cutcalculator.aggiornamento.Aggiornamento;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * All'avvio cerca su GitHub una versione più nuova e, se l'utente accetta, la installa al posto di
 * questa e riapre l'app.
 * <p>
 * L'exe in uso non si può sovrascrivere: lo fa uno script PowerShell che aspetta la chiusura di
 * questo processo, copia i file nuovi sopra i vecchi e riavvia. Copiare sopra senza cancellare è
 * innocuo: un jar rimasto orfano non conta, il classpath lo elenca {@code app/CutCalculator.cfg}.
 * <p>
 * Funziona solo dall'eseguibile: da Gradle o dall'IDE le proprietà di jpackage mancano e non si
 * cerca niente, così uno sviluppatore non si ritrova la propria build sostituita.
 */
final class Aggiornatore {

    private static final String SCRIPT = """
            param($processo, $nuova, $cartella, $eseguibile)
            Wait-Process -Id $processo -ErrorAction SilentlyContinue
            robocopy $nuova $cartella /E /R:10 /W:1 | Out-Null
            Start-Process $eseguibile
            """;

    private Aggiornatore() {
    }

    /** Non blocca: la ricerca gira in un thread suo, e senza rete non dice niente. */
    static void controlla(Stage finestra) {
        String installata = System.getProperty("jpackage.app-version");
        String eseguibile = System.getProperty("jpackage.app-path");
        if (installata == null || eseguibile == null) {
            return;
        }
        inSottofondo("aggiornamenti", () -> {
            try {
                Aggiornamento nuovo = Aggiornamenti.cerca(installata, "-windows-x64.zip");
                if (nuovo != null) {
                    Platform.runLater(() -> proponi(finestra, nuovo, installata, Path.of(eseguibile)));
                }
            } catch (IOException senzaRete) {
                // si riprova al prossimo avvio
            }
        });
    }

    private static void proponi(Stage finestra, Aggiornamento nuovo, String installata, Path eseguibile) {
        Path cartella = eseguibile.getParent();
        // Sotto "Programmi" lo script fallirebbe e al riavvio si riproporrebbe lo stesso aggiornamento.
        if (!Files.isWritable(cartella)) {
            Dialoghi.informa("Aggiornamento disponibile", "È uscita la versione " + nuovo.getVersione()
                    + ", ma CutCalculator non può scrivere in " + cartella + ".\nScaricala da "
                    + "https://github.com/smakkia/CutCalculator/releases/latest");
            return;
        }
        if (!Dialoghi.conferma("Aggiornamento disponibile", "È uscita la versione " + nuovo.getVersione()
                + " (hai la " + installata + "). Installarla ora?\n\nCutCalculator la scarica, si chiude "
                + "e si riapre da solo: il lavoro è già salvato.")) {
            return;
        }
        String titolo = finestra.getTitle();
        finestra.setTitle(titolo + " — download della versione " + nuovo.getVersione() + "…");
        inSottofondo("aggiornamento", () -> {
            try {
                Path nuova = scaricaEstrai(nuovo);
                Platform.runLater(() -> installa(nuova, cartella, eseguibile));
            } catch (IOException | RuntimeException errore) {
                Platform.runLater(() -> {
                    finestra.setTitle(titolo);
                    Dialoghi.errore("Aggiornamento non riuscito", errore);
                });
            }
        });
    }

    /** Scarica lo zip in una cartella temporanea e lo estrae: restituisce la cartella con l'exe nuovo. */
    private static Path scaricaEstrai(Aggiornamento nuovo) throws IOException {
        Path temporanea = Files.createTempDirectory("CutCalculator-aggiornamento");
        Path zip = temporanea.resolve("aggiornamento.zip");
        Aggiornamenti.scarica(nuovo.getIndirizzo(), zip);
        Path estratta = temporanea.resolve("estratta");
        try (ZipInputStream voci = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry voce; (voce = voci.getNextEntry()) != null; ) {
                Path file = estratta.resolve(voce.getName()).normalize();
                if (!file.startsWith(estratta)) {
                    throw new IOException("Voce sospetta nello zip: " + voce.getName());
                }
                if (voce.isDirectory()) {
                    Files.createDirectories(file);
                } else {
                    Files.createDirectories(file.getParent());
                    Files.copy(voci, file);
                }
            }
        }
        Path cartella = estratta.resolve("CutCalculator");
        if (!Files.isRegularFile(cartella.resolve("CutCalculator.exe"))) {
            throw new IOException("Lo zip scaricato non contiene CutCalculator.exe");
        }
        return cartella;
    }

    private static void installa(Path nuova, Path cartella, Path eseguibile) {
        try {
            Path script = nuova.resolveSibling("aggiorna.ps1");
            Files.writeString(script, SCRIPT);
            new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-WindowStyle", "Hidden", "-File", script.toString(),
                    "-processo", String.valueOf(ProcessHandle.current().pid()),
                    "-nuova", nuova.toString(), "-cartella", cartella.toString(),
                    "-eseguibile", eseguibile.toString())
                    .inheritIO()
                    .start();
        } catch (IOException errore) {
            Dialoghi.errore("Aggiornamento non riuscito", errore);
            return;
        }
        Platform.exit();
    }

    private static void inSottofondo(String nome, Runnable lavoro) {
        Thread thread = new Thread(lavoro, nome);
        thread.setDaemon(true);
        thread.start();
    }
}
