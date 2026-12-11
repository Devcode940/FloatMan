package com.example.managers

class SmartSearch {
    fun resolveUrl(query: String): String {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return "https://www.google.com"

        // Detection: Contains '.' and has no spaces = URL
        val hasDot = trimmed.contains(".")
        val hasSpace = trimmed.contains(" ")

        return if (hasDot && !hasSpace) {
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        } else {
            "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
    }
}
