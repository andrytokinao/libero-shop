package com.houssen.liberoshop.printer.driver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.attribute.standard.PrinterIsAcceptingJobs;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Accès aux imprimantes déjà déclarées dans l'OS (Windows, CUPS sous Linux/macOS).
 *
 * <p>C'est le POINT UNIQUE d'accès aux imprimantes système de toute l'application : découverte
 * ({@code PrinterDiscoveryService}), auto-enregistrement ({@code PrinterAutoRegistrationService})
 * et dispatch d'impression ({@code SystemPrintDriver}, {@code EscPosRawSystemDriver}) passent tous
 * par {@link #all()} ou {@link #find(String)}. Les pseudo-imprimantes installées par Windows/Office
 * (OneNote, Fax, Microsoft Print to PDF, Microsoft XPS Document Writer...) y sont filtrées une fois
 * pour toutes : elles n'apparaissent plus jamais dans la découverte, ne sont plus jamais
 * auto-enregistrées, et {@link #find(String)} les ignore donc même une impression ne peut plus les
 * atteindre. Toute nouvelle façon de lister les imprimantes doit passer par cette classe plutôt que
 * d'appeler {@link PrintServiceLookup} directement, sous peine de réintroduire le problème ailleurs.
 */
public final class SystemPrinters {

    private static final Logger log = LoggerFactory.getLogger(SystemPrinters.class);

    // Pseudo-imprimantes installées par Windows/Office : ce ne sont pas des périphériques
    // physiques (pas de papier, pas de port, rien à imprimer "pour de vrai"), donc on les exclut
    // partout où l'application regarde les imprimantes système. Les libellés varient selon la
    // langue de l'OS (ex. "Envoyer à OneNote 16" en FR, "Send to OneNote 16" en EN), d'où des
    // motifs plutôt que des égalités strictes sur les noms traduits.
    private static final List<Pattern> VIRTUAL_PRINTER_PATTERNS = List.of(
            Pattern.compile("(?i)onenote"),
            Pattern.compile("(?i)^fax$"),
            Pattern.compile("(?i)microsoft print to pdf"),
            Pattern.compile("(?i)microsoft xps document writer"),
            Pattern.compile("(?i)^microsoft shared fax driver$")
    );

    private SystemPrinters() {
    }

    /** Toutes les imprimantes système réelles, pseudo-imprimantes Windows/Office exclues. */
    public static List<PrintService> all() {
        try {
            return List.of(PrintServiceLookup.lookupPrintServices(null, null)).stream()
                    .filter(ps -> !isVirtual(ps.getName()))
                    .toList();
        } catch (RuntimeException | LinkageError e) {
            log.warn("Impossible de lister les imprimantes système : {}", e.toString());
            return List.of();
        }
    }

    /** Recherche par nom parmi les imprimantes réelles ; une pseudo-imprimante Windows reste introuvable. */
    public static Optional<PrintService> find(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return all().stream().filter(p -> p.getName().equalsIgnoreCase(name)).findFirst();
    }

    /**
     * L'imprimante par défaut de l'OS, sauf si c'est une pseudo-imprimante Windows/Office
     * (ex. « Microsoft Print to PDF » souvent définie par défaut) : dans ce cas on renvoie vide,
     * pour ne pas qu'un appelant la prenne comme imprimante A4 par défaut de l'application.
     */
    public static Optional<PrintService> defaultService() {
        try {
            return Optional.ofNullable(PrintServiceLookup.lookupDefaultPrintService())
                    .filter(ps -> !isVirtual(ps.getName()));
        } catch (RuntimeException | LinkageError e) {
            return Optional.empty();
        }
    }

    public static boolean isAccepting(PrintService service) {
        PrinterIsAcceptingJobs accepting = service.getAttribute(PrinterIsAcceptingJobs.class);
        return accepting == null || accepting == PrinterIsAcceptingJobs.ACCEPTING_JOBS;
    }

    /** true si {@code printerName} désigne une pseudo-imprimante Windows/Office (pas un périphérique physique). */
    public static boolean isVirtual(String printerName) {
        if (printerName == null) {
            return false;
        }
        return VIRTUAL_PRINTER_PATTERNS.stream().anyMatch(p -> p.matcher(printerName).find());
    }
}
