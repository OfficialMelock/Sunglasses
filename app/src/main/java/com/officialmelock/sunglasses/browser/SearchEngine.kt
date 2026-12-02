// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import com.officialmelock.sunglasses.i18n.trNonCompose
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class SearchEngine(
    val id: String,
    private val displayNameDe: String,
    private val displayNameEn: String,
    val homeUrl: String,
    private val queryTemplate: String
) {
    DUCKDUCKGO(
        id = "duckduckgo",
        displayNameDe = "DuckDuckGo (Anonym)",
        displayNameEn = "DuckDuckGo (Anonymous)",
        homeUrl = "https://duckduckgo.com/",
        queryTemplate = "https://duckduckgo.com/?q=%s"
    ),
    STARTPAGE(
        id = "startpage",
        displayNameDe = "Startpage (Privat)",
        displayNameEn = "Startpage (Private)",
        homeUrl = "https://www.startpage.com/",
        queryTemplate = "https://www.startpage.com/sp/search?query=%s"
    ),
    QWANT(
        id = "qwant",
        displayNameDe = "Qwant (EU-Datenschutz)",
        displayNameEn = "Qwant (EU Privacy)",
        homeUrl = "https://www.qwant.com/",
        queryTemplate = "https://www.qwant.com/?q=%s"
    );

    val displayName: String
        get() = trNonCompose(displayNameDe, displayNameEn)

    fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return queryTemplate.replace("%s", encoded)
    }

    companion object {
        fun fromId(id: String?): SearchEngine {
            return entries.firstOrNull { it.id == id } ?: DUCKDUCKGO
        }
    }
}
