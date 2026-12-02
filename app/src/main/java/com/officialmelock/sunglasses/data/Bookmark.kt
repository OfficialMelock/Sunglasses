// Copyright (c) 2026 OfficialMelock. All rights reserved.
// Publisher: OfficialMelock

package com.officialmelock.sunglasses.data

data class Bookmark(
    val id: String,
    val title: String,
    val url: String,
    val folder: String = "Allgemein",
    val createdAt: Long = System.currentTimeMillis()
)
