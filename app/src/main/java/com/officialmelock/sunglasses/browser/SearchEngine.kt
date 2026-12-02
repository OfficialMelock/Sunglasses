// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.browser

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val homeUrl: String,
    private val queryTemplate: String
) {
    DUCKDUCKGO(
        id = "duckduckgo",
        displayName = "DuckDuckGo (Anonym)",
        homeUrl = "https://duckduckgo.com/",
        queryTemplate = "https://duckduckgo.com/?q=%s"
    ),
    STARTPAGE(
        id = "startpage",
        displayName = "Startpage (Privat)",
        homeUrl = "https://www.startpage.com/",
        queryTemplate = "https://www.startpage.com/sp/search?query=%s"
    ),
    QWANT(
        id = "qwant",
        displayName = "Qwant (EU-Datenschutz)",
        homeUrl = "https://www.qwant.com/",
        queryTemplate = "https://www.qwant.com/?q=%s"
    );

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
