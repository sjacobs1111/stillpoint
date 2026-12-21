package com.stillpoint.wuwei.sync

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight zero-dependency Google Sheets CSV fetcher for Oasis 無為 prompt decks.
 * Supports both:
 *  - "File -> Share -> Publish to web -> CSV" links (.../pub?output=csv)
 *  - Standard Google Sheets share links (.../spreadsheets/d/<ID>/edit...), auto-converted
 *    to .../export?format=csv
 */
object SheetPromptSync {
    const val AUTO_SYNC_INTERVAL_MS = 24 * 60 * 60 * 1000L // Once per day

    sealed class SyncResult {
        data class Success(val prompts: List<String>, val resolvedUrl: String) : SyncResult()
        data class Error(val message: String) : SyncResult()
    }

    fun normalizeSheetCsvUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null

        // Already a CSV export / publish-to-web URL
        if (trimmed.contains("output=csv") || trimmed.contains("format=csv") || trimmed.endsWith(".csv")) {
            return trimmed
        }

        // Convert standard Google Sheets URL to direct CSV export
        val sheetIdRegex = Regex("https?://docs\\.google\\.com/spreadsheets/d/([a-zA-Z0-9_-]+)")
        val match = sheetIdRegex.find(trimmed)
        if (match != null) {
            val id = match.groupValues[1]
            val gidRegex = Regex("[?&#]gid=([0-9]+)")
            val gidMatch = gidRegex.find(trimmed)
            val gidParam = if (gidMatch != null) "&gid=${gidMatch.groupValues[1]}" else ""
            return "https://docs.google.com/spreadsheets/d/$id/export?format=csv$gidParam"
        }

        return trimmed
    }

    fun fetchPrompts(rawUrl: String): SyncResult {
        val csvUrl = normalizeSheetCsvUrl(rawUrl)
            ?: return SyncResult.Error("Please paste a valid Google Sheets link.")

        var conn: HttpURLConnection? = null
        return try {
            val url = URL(csvUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "text/csv,text/plain;q=0.9,*/*;q=0.8")
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                return SyncResult.Error("Sheet returned HTTP $code. Make sure it's published to web (CSV) or viewable by anyone with the link.")
            }

            val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            if (body.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                body.trimStart().startsWith("<html", ignoreCase = true)
            ) {
                return SyncResult.Error("Received a web page instead of CSV. In Google Sheets, use File → Share → Publish to web → CSV.")
            }

            val prompts = parsePromptsFromCsv(body)
            if (prompts.isEmpty()) {
                return SyncResult.Error("Connected, but no prompts were found in column A.")
            }
            SyncResult.Success(prompts, csvUrl)
        } catch (e: Exception) {
            SyncResult.Error("Could not reach sheet: ${e.localizedMessage ?: "network error"}")
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Parses the first column of a CSV (RFC-4180 quote aware), skips an optional header row
     * ("Prompt", "Quote", "Message", "Text", "Cue", "Reminder"), and skips blank or inactive rows.
     */
    fun parsePromptsFromCsv(csv: String): List<String> {
        val rows = parseCsvRows(csv)
        if (rows.isEmpty()) return emptyList()

        val headerWords = setOf("prompt", "prompts", "quote", "quotes", "message", "messages", "text", "cue", "reminder", "reminders")
        val firstCell = rows.first().firstOrNull()?.trim()?.lowercase().orEmpty()
        val hasHeader = firstCell in headerWords
        val headers = if (hasHeader) rows.first().map { it.trim().lowercase() } else emptyList()
        val activeColIdx = headers.indexOfFirst { it == "active" || it == "enabled" }

        val dataRows = if (hasHeader) rows.drop(1) else rows
        val result = mutableListOf<String>()

        for (row in dataRows) {
            val text = row.firstOrNull()?.trim().orEmpty()
            if (text.isEmpty()) continue

            // Optional Active/Enabled column support (TRUE/FALSE/YES/NO)
            if (activeColIdx in row.indices) {
                val flag = row[activeColIdx].trim().lowercase()
                if (flag == "false" || flag == "no" || flag == "0" || flag == "off") {
                    continue
                }
            }
            result.add(text)
        }
        return result.distinct()
    }

    private fun parseCsvRows(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        // Strip UTF-8 BOM if present
        val cleaned = if (csv.startsWith("\uFEFF")) csv.substring(1) else csv

        while (i < cleaned.length) {
            val ch = cleaned[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < cleaned.length && cleaned[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < cleaned.length && cleaned[i + 1] == '\n') i++
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
        }
        return rows
    }
}
