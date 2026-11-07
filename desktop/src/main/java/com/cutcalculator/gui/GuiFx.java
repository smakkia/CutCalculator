package com.cutcalculator.gui;

import com.cutcalculator.app.Controller;
import com.cutcalculator.app.View;
import com.cutcalculator.catalogo.Catalogo;
import com.cutcalculator.dominio.Avanzo;
import com.cutcalculator.dominio.Ordine;
import com.cutcalculator.ottimizzatore.PianoDiTaglio;
import com.cutcalculator.pianificazione.DistintaOrdine;
import com.cutcalculator.persistenza.ArchivioCalcoli;
import com.cutcalculator.persistenza.ArchivioImpostazioni;
import com.cutcalculator.persistenza.ArchivioMagazzino;
import com.cutcalculator.persistenza.ArchivioOrdini;
import com.cutcalculator.persistenza.ArchivioRipristino;
import com.cutcalculator.persistenza.CartellaDati;
import com.cutcalculator.pianificazione.EvasioneOrdini;
import com.cutcalculator.preventivo.Preventivo;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Realizzazione grafica di {@link View}: monta la finestra JavaFX sopra lo stesso
 * {@link Controller} che usa il client testuale — il core non sa quale front-end lo stia usando.
 * <p>
 * Qui c'è solo il <b>wiring</b> (catalogo, archivi su disco, caricamento dell'FXML radice): tutta
 * l'interazione vive nelle schermate ({@link SchermataPrincipale} e i suoi tab), disegnate in
 * SceneBuilder e collegate via {@code fx:controller}. I metodi di {@code View} sono deleghe alla
 * schermata principale, che sa quale tab mostrare.
 * <p>
 * Non si lancia da qui: il {@code main} sta in {@link GuiApp} (vedi il perché nel suo javadoc).
 */
public final class GuiFx extends Application implements View {

    // La cartella vecchia era dati/ accanto all'eseguibile: al primo avvio i suoi file traslocano.
    private static final Path CARTELLA_DATI = CartellaDati.prepara(CartellaDati.desktop(), Path.of("dati"));
    private static final Path FILE_MAGAZZINO = CARTELLA_DATI.resolve("magazzino.csv");
    private static final Path FILE_ORDINI = CARTELLA_DATI.resolve("ordini.csv");
    private static final Path FILE_IMPOSTAZIONI = CARTELLA_DATI.resolve("impostazioni.properties");

    private Stage finestra;
    private SchermataPrincipale schermata;

    @Override
    public void start(Stage finestra) {
        this.finestra = finestra;
        applicaStile();
        Catalogo catalogo = Catalogo.completo();
        ArchivioMagazzino archivio = new ArchivioMagazzino(FILE_MAGAZZINO, catalogo);
        ArchivioOrdini archivioOrdini = new ArchivioOrdini(FILE_ORDINI, catalogo);
        ArchivioImpostazioni impostazioni = new ArchivioImpostazioni(FILE_IMPOSTAZIONI);
        Controller controller;
        try {
            controller = new Controller(catalogo, archivio, archivioOrdini, impostazioni,
                    new ArchivioCalcoli(CARTELLA_DATI), new ArchivioRipristino(CARTELLA_DATI, catalogo));
        } catch (RuntimeException illeggibile) {
            // ⚠️ L'exe non ha console: senza questo avviso un file dati rovinato chiudeva l'app in
            // silenzio, e sembrava che non si aprisse più.
            Dialoghi.errore("CutCalculator non riesce a partire",
                    Objects.requireNonNullElse(illeggibile.getMessage(), illeggibile.toString())
                            + "\n\nSuccede se il PC si è spento mentre l'app salvava. Sposta il file "
                            + "indicato fuori da " + CARTELLA_DATI + " (non cancellarlo: si può "
                            + "recuperare) e riapri CutCalculator.");
            Platform.exit();
            return;
        }
        avvia(controller);
    }

    /**
     * Mette {@code stile.css} su ogni finestra che si apre, dialoghi compresi: ognuno ha la sua
     * {@code Scene}, e un foglio messo solo sulla principale lascerebbe gli {@code Alert} in Modena.
     * Solo gli {@code Stage}: i popup (tendine, menu) prendono già lo stile dal controllo che li apre.
     */
    private static void applicaStile() {
        String stile = GuiFx.class.getResource("stile.css").toExternalForm();
        Window.getWindows().addListener((ListChangeListener<Window>) cambio -> {
            while (cambio.next()) {
                for (Window aperta : cambio.getAddedSubList()) {
                    if (aperta instanceof Stage && !aperta.getScene().getStylesheets().contains(stile)) {
                        aperta.getScene().getStylesheets().add(stile);
                    }
                }
            }
        });
    }

    /**
     * Carica l'FXML radice, gli passa il controller e mostra la finestra. A differenza della CLI
     * non blocca: da qui in poi guida tutto il thread degli eventi JavaFX.
     */
    @Override
    public void avvia(Controller controller) {
        FXMLLoader caricatore = new FXMLLoader(getClass().getResource("principale.fxml"));
        Parent radice;
        try {
            radice = caricatore.load();
        } catch (IOException e) {
            throw new UncheckedIOException("FXML non caricabile: principale.fxml", e);
        }
        schermata = caricatore.getController();
        schermata.inizializza(controller);
        finestra.setTitle("CutCalculator");
        Icone.applica(finestra);
        finestra.setScene(new Scene(radice, 1280, 720));
        finestra.show();
        Aggiornatore.controlla(finestra);
    }

    // --- Viste sui dati: deleghe alla schermata principale ------------------------------

    @Override
    public void catalogo(Catalogo catalogo) {
        schermata.mostraCatalogo(catalogo);
    }

    @Override
    public void ordine(Ordine ordine) {
        schermata.mostraOrdine(ordine);
    }

    @Override
    public void magazzino(List<Avanzo> avanzi) {
        schermata.mostraMagazzino();
    }

    @Override
    public void distinta(List<DistintaOrdine> distinte) {
        schermata.mostraDistinta(distinte);
    }

    @Override
    public void piano(PianoDiTaglio piano) {
        schermata.mostraPiano(piano);
    }

    @Override
    public void sfridi(PianoDiTaglio piano) {
        schermata.mostraSfridi(piano);
    }

    @Override
    public void preventivo(Preventivo preventivo) {
        schermata.mostraPreventivo(preventivo);
    }

    @Override
    public void evasione(EvasioneOrdini evasione) {
        schermata.mostraEvasione(evasione);
    }
}
