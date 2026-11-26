package cz.recaption.core

/**
 * Oprava jednoho konkrétního místa v knihovně chiaki-ng (submodul `third_party/chiaki-ng` – needituje
 * se přímo, viz CLAUDE.md): `chiaki_takion_send_raw` v `lib/src/takion.c` volá `send()` na `takion->sock`
 * bez kontroly, že ho mezitím nezavřelo jiné vlákno. Konec spojení zavírá socket bez zámku, zatímco
 * heartbeat / zpětná vazba (feedback state) může posílat souběžně – v témže souboru je u toho dokonce
 * komentář „Other threads (e.g. the heartbeat or an IDR request) may still send data“. Na zavřeném
 * socketu pak `send()` vrátí EBADF („Bad file descriptor“) – přesně hlášení testera XB44-3PKC po hodině
 * hraní (CLAUDE.md, oddíl „Opakované krátké výpadky“), appka se po pár takových výpadcích za sebou sama
 * restartuje (`Ps5.flapping`), ale skutečná příčina v chiaki-ng opravená nebyla.
 *
 * Tahle záplata (25. 11. 2026, přání majitele) chytá nejčastější případ (socket je v tu chvíli už
 * prokazatelně zavřený) a odlišuje ho tichým INFO logem od skutečné síťové chyby, místo aby appka hlásila
 * chybu a sama se restartovala. Úplný souběh přesně v okamžiku zavírání (vyžadoval by vlastní zámek kolem
 * `sock` a zásah do inicializace/úklidu celé struktury) zůstává – takovou větší změnu by bez C kompilátoru
 * po ruce nešlo spolehlivě ověřit, jen přečíst. Neověřeno na skutečném PS5/TCL.
 *
 * Patchuje se při sestavení (úloha `patchTakion` v `app/build.gradle.kts`, hned vedle `patchChiaki`) –
 * submodul samotný zůstává čistý. Když chiaki-ng tahle místa změní, [patch] to pozná a sestavení skončí
 * chybou (ne potichu bez opravy).
 */
object ChiakiPatch {
    private const val SEND_LINE = "\tint r = send(takion->sock, buf, buf_size, 0);"
    private const val ERROR_LINE = "\t\tCHIAKI_LOGE(takion->log, \"Takion failed to send raw: \" CHIAKI_SOCKET_ERROR_FMT, CHIAKI_SOCKET_ERROR_VALUE);"
    private const val MARKER = "ReCaption: Takion send_raw"

    private const val SEND_GUARD =
        "\t// $MARKER (25. 11. 2026, tester XB44-3PKC): konec spojeni zavira sock bez zamku, zatimco\n" +
        "\t// heartbeat/zpetna vazba muze posilat soubezne - send() na zavreny socket pak hlasi EBADF.\n" +
        "\tif(CHIAKI_SOCKET_IS_INVALID(takion->sock))\n" +
        "\t{\n" +
        "\t\tCHIAKI_LOGI(takion->log, \"$MARKER: socket uz byl zavreny, preskakuji\");\n" +
        "\t\treturn CHIAKI_ERR_DISCONNECTED;\n" +
        "\t}\n" +
        SEND_LINE

    private const val ERROR_GUARD =
        "#ifndef _WIN32\n" +
        "\t\tif(errno == EBADF)\n" +
        "\t\t{\n" +
        "\t\t\tCHIAKI_LOGI(takion->log, \"$MARKER: socket se zavrel behem send(), preskakuji\");\n" +
        "\t\t\treturn CHIAKI_ERR_DISCONNECTED;\n" +
        "\t\t}\n" +
        "#endif\n" +
        ERROR_LINE

    /**
     * Vrátí obsah `takion.c` se zapojenou opravou. Soubor se při sestavení patchuje pokaždé (ne jen
     * jednou, podobně jako úloha `patchChiaki`) - je-li záplata zapojená už z dřívějška, vrátí se beze
     * změny. Vyhodí [IllegalArgumentException], když se text v chiaki-ng od záplaty liší (nová verze
     * submodulu) - sestavení pak skončí chybou, ne potichu beze změny.
     */
    fun patch(takionC: String): String {
        if (takionC.contains(MARKER)) return takionC
        require(takionC.contains(SEND_LINE)) { "chiaki-ng: chiaki_takion_send_raw (volání send()) se změnilo - zkontroluj a uprav ChiakiPatch" }
        require(takionC.contains(ERROR_LINE)) { "chiaki-ng: chiaki_takion_send_raw (log chyby) se změnilo - zkontroluj a uprav ChiakiPatch" }
        return takionC
            .replaceFirst(SEND_LINE, SEND_GUARD)
            .replaceFirst(ERROR_LINE, ERROR_GUARD)
    }
}
