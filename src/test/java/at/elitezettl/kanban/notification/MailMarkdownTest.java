package at.elitezettl.kanban.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The mail renderer of the Markdown subset, checked against the scenarios of the web-markdown spec.
 */
class MailMarkdownTest {

    @Test
    void emptyLineKeepsItsHeight() {
        assertThat(MailMarkdown.line("")).isEqualTo("&nbsp;");
    }

    @Test
    void unclosedMarkerStaysAsWritten() {
        assertThat(MailMarkdown.line("Preis *ca. 300 €")).isEqualTo("Preis *ca. 300 €");
    }

    @Test
    void escapedMarker() {
        assertThat(MailMarkdown.line("Datei \\*.pdf schicken")).isEqualTo("Datei *.pdf schicken");
    }

    @Test
    void unsupportedSyntaxStaysText() {
        assertThat(MailMarkdown.line("> Zitat")).isEqualTo("&gt; Zitat");
        assertThat(MailMarkdown.line("| a | b |")).isEqualTo("| a | b |");
    }

    @Test
    void boldAndItalic() {
        assertThat(MailMarkdown.line("**Dringend:** Drucker *heute* tauschen"))
                .isEqualTo("<b>Dringend:</b> Drucker <i>heute</i> tauschen");
        assertThat(MailMarkdown.line("***beides***")).isEqualTo("<b><i>beides</i></b>");
    }

    @Test
    void underscoresInsideAWord() {
        assertThat(MailMarkdown.line("Ordner alt_neu_2026 löschen")).isEqualTo("Ordner alt_neu_2026 löschen");
    }

    @Test
    void colourHighlights() {
        assertThat(MailMarkdown.line("Betrifft ==🔴Applikation== und ==🟢Netzwerk=="))
                .isEqualTo("Betrifft <span style=\"background-color: #ffb8b8;\">Applikation</span> und "
                        + "<span style=\"background-color: #c8efc0;\">Netzwerk</span>");
        assertThat(MailMarkdown.line("==Wichtig== bis Freitag"))
                .isEqualTo("<span style=\"background-color: #fff08a;\">Wichtig</span> bis Freitag");
    }

    @Test
    void boldInsideAHighlight() {
        assertThat(MailMarkdown.line("**Dringend:** ==🔴Server== neu starten"))
                .isEqualTo("<b>Dringend:</b> <span style=\"background-color: #ffb8b8;\">Server</span> neu starten");
        assertThat(MailMarkdown.line("==🔵**Server**==")).contains("background-color: #c9dfff", "<b>Server</b>");
    }

    @Test
    void bulletAndNumberedItems() {
        assertThat(MailMarkdown.line("- Monitor")).isEqualTo("&bull;&nbsp;Monitor");
        assertThat(MailMarkdown.line("1. Rechner holen")).isEqualTo("1.&nbsp;Rechner holen");
    }

    @Test
    void checkboxes() {
        assertThat(MailMarkdown.line("- [ ] An Luki übergeben")).isEqualTo("&#9744;&nbsp;An Luki übergeben");
        assertThat(MailMarkdown.line("- [x] Rechner holen"))
                .isEqualTo("&#9745;&nbsp;<span style=\"color: #59636e;\">Rechner holen</span>");
        assertThat(MailMarkdown.line("- [X] Rechner holen")).startsWith("&#9745;");
    }

    @Test
    void nestedItem() {
        assertThat(MailMarkdown.line("  - Monitor")).isEqualTo("&nbsp;&nbsp;&nbsp;&nbsp;&bull;&nbsp;Monitor");
    }

    @Test
    void namedAndBareLinks() {
        assertThat(MailMarkdown.line("Anleitung: [Wiki](https://wiki.example.com/drucker)"))
                .isEqualTo("Anleitung: <a href=\"https://wiki.example.com/drucker\" "
                        + "style=\"color: #0969da; text-decoration: underline;\">Wiki</a>");
        assertThat(MailMarkdown.line("Siehe https://example.com/ticket/42."))
                .contains("<a href=\"https://example.com/ticket/42\"").endsWith("</a>.");
        assertThat(MailMarkdown.line("[Mail](mailto:office@example.com)")).contains("href=\"mailto:office@example.com\"");
    }

    @Test
    void unsafeSchemeIsNoLink() {
        assertThat(MailMarkdown.line("[klick](javascript:alert(1))")).isEqualTo("[klick](javascript:alert(1))");
    }

    @Test
    void headingsAreNoLargerThanTheTitle() {
        assertThat(MailMarkdown.line("## Ablauf")).isEqualTo("<span style=\"font-weight: bold; font-size: 15px;\">"
                + "Ablauf</span>");
        assertThat(MailMarkdown.line("# Hinweis")).contains("font-size: 16px;");
        assertThat(MailMarkdown.line("###### Klein")).contains("font-size: 14px;");
    }

    @Test
    void inlineCodeIsNotInterpreted() {
        assertThat(MailMarkdown.line("Befehl `ipconfig /all` ausführen"))
                .contains(">ipconfig /all</span>", "monospace").doesNotContain("`");
        assertThat(MailMarkdown.line("Pfad `C:\\temp\\*_alt_*` löschen"))
                .contains(">C:\\temp\\*_alt_*</span>").doesNotContain("<i>");
        assertThat(MailMarkdown.line("Taste ` drücken")).isEqualTo("Taste ` drücken");
    }

    @Test
    void codeBlock() {
        List<String> lines = List.of("Drucker einrichten", "```bash", "  lpadmin -p HP -E", "- [ ] kein Punkt",
                "```");

        assertThat(MailMarkdown.codeBlockLines(lines, 1)).containsExactlyInAnyOrder(1, 2, 3, 4);
        assertThat(MailMarkdown.codeLine("```bash")).isEqualTo("&nbsp;");
        assertThat(MailMarkdown.codeLine("  lpadmin -p HP -E")).contains(">&nbsp;&nbsp;lpadmin -p HP -E<");
        assertThat(MailMarkdown.codeLine("- [ ] kein Punkt")).contains("- [ ]").doesNotContain("&#9744;");
    }

    @Test
    void fenceWithoutAClosingFence() {
        assertThat(MailMarkdown.codeBlockLines(List.of("Notiz", "```", "- [ ] Toner"), 1)).isEmpty();
    }

    @Test
    void htmlInTheTextIsEscaped() {
        assertThat(MailMarkdown.line("<img src=\"https://example.com/x.png\">"))
                .isEqualTo("&lt;img src=&quot;https://example.com/x.png&quot;&gt;");
        assertThat(MailMarkdown.line("<script>alert(1)</script>"))
                .isEqualTo("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(MailMarkdown.line("**<b>fett</b>**")).isEqualTo("<b>&lt;b&gt;fett&lt;/b&gt;</b>");
    }

    @Test
    void linkAddressIsEscapedAsAnAttribute() {
        assertThat(MailMarkdown.line("[x](https://example.com/?a=\"b\"&c)"))
                .contains("href=\"https://example.com/?a=&quot;b&quot;&amp;c\"");
    }
}
