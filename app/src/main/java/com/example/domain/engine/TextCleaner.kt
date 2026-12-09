package com.example.domain.engine

object TextCleaner {

    private val wikiHeadingRegex = Regex("""(?m)^\s*={2,6}\s*.*?\s*={2,6}\s*$""")
    private val citationBracketRegex = Regex("""\[\s*(?:\d+|[a-zA-Z]|citation needed|note \d+|update|clarification needed|edit|better source needed)\s*]""", RegexOption.IGNORE_CASE)
    private val latexCommandRegex = Regex("""\\(?:cite|ref|label|emph|textbf|textit)\{([^}]*)\}""")
    private val inlineMathRegex = Regex("""\$([^$]{1,40})\$""")
    private val multiSpaceRegex = Regex("""[ \t]{2,}""")
    private val multiNewlineRegex = Regex("""\n{3,}""")

    fun cleanWikiExtract(rawText: String, maxWords: Int = 520): String {
        var cleaned = rawText
            .replace("\r\n", "\n")
            .replace(wikiHeadingRegex, "\n")
            .replace(citationBracketRegex, "")

        val filteredParagraphs = cleaned
            .split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { paragraph ->
                if (paragraph.isBlank()) return@filter false
                val words = paragraph.split(Regex("""\s+"""))
                // Drop standalone heading-like lines that lack terminal punctuation and are short
                val looksLikeHeading = words.size <= 7 &&
                    !paragraph.endsWith(".") &&
                    !paragraph.endsWith("!") &&
                    !paragraph.endsWith("?") &&
                    !paragraph.endsWith("\"")
                val isWikiBoilerplate = paragraph.startsWith("See also", ignoreCase = true) ||
                    paragraph.startsWith("References", ignoreCase = true) ||
                    paragraph.startsWith("External links", ignoreCase = true) ||
                    paragraph.startsWith("Further reading", ignoreCase = true) ||
                    paragraph.startsWith("Notes", ignoreCase = true)
                !looksLikeHeading && !isWikiBoilerplate
            }

        return capToCompleteSentences(filteredParagraphs.joinToString("\n\n"), maxWords)
    }

    fun cleanGutenbergExcerpt(rawStreamText: String, maxWords: Int = 480): String {
        val normalized = rawStreamText.replace("\r\n", "\n")
        val startMarkerIdx = normalized.indexOf("*** START OF")
        val bodyAfterHeader = if (startMarkerIdx != -1) {
            val lineEnd = normalized.indexOf('\n', startMarkerIdx)
            if (lineEnd != -1) normalized.substring(lineEnd + 1) else normalized
        } else {
            normalized
        }

        val endMarkerIdx = bodyAfterHeader.indexOf("*** END OF")
        val trimmedBody = if (endMarkerIdx != -1) {
            bodyAfterHeader.substring(0, endMarkerIdx)
        } else {
            bodyAfterHeader
        }

        // Skip table of contents / chapter headings at the very start until we hit substantial prose
        val paragraphs = trimmedBody
            .split(Regex("""\n\s*\n"""))
            .map { para ->
                para.replace('\n', ' ')
                    .replace(multiSpaceRegex, " ")
                    .trim()
            }
            .filter { para ->
                val wordCount = para.split(Regex("""\s+""")).size
                wordCount >= 18 && !para.uppercase().startsWith("CHAPTER") &&
                    !para.uppercase().startsWith("CONTENTS") &&
                    !para.startsWith("Illustration", ignoreCase = true)
            }

        val selected = if (paragraphs.size > 2) paragraphs.drop(1).take(5) else paragraphs.take(4)
        val joined = selected.joinToString("\n\n")
        return capToCompleteSentences(joined, maxWords)
    }

    fun cleanArxivAbstract(rawAbstract: String): String {
        val cleaned = rawAbstract
            .replace("\r\n", "\n")
            .replace('\n', ' ')
            .replace(latexCommandRegex, "$1")
            .replace(inlineMathRegex, "$1")
            .replace(multiSpaceRegex, " ")
            .trim()
        return cleaned
    }

    fun cleanCustomText(rawText: String, maxWords: Int = 650): String {
        val cleaned = rawText
            .replace("\r\n", "\n")
            .replace(wikiHeadingRegex, "\n")
            .replace(citationBracketRegex, "")
            .replace(multiSpaceRegex, " ")
            .replace(multiNewlineRegex, "\n\n")
            .trim()
        return capToCompleteSentences(cleaned, maxWords)
    }

    fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        return text.trim().split(Regex("""\s+""")).count { token ->
            token.any { it.isLetterOrDigit() }
        }
    }

    private fun capToCompleteSentences(text: String, maxWords: Int): String {
        val paragraphs = text.split(Regex("""\n{2,}""")).map { it.trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) return ""

        val resultParagraphs = mutableListOf<String>()
        var accumulatedWords = 0

        for (para in paragraphs) {
            val paraWords = countWords(para)
            if (accumulatedWords + paraWords <= maxWords) {
                resultParagraphs.add(para)
                accumulatedWords += paraWords
            } else if (resultParagraphs.isEmpty()) {
                // Keep at least first few complete sentences of the first paragraph
                val sentences = para.split(Regex("""(?<=[.!?])\s+"""))
                val builder = StringBuilder()
                for (sentence in sentences) {
                    val sWords = countWords(sentence)
                    if (accumulatedWords + sWords <= maxWords || builder.isEmpty()) {
                        if (builder.isNotEmpty()) builder.append(' ')
                        builder.append(sentence)
                        accumulatedWords += sWords
                    } else {
                        break
                    }
                }
                if (builder.isNotEmpty()) resultParagraphs.add(builder.toString())
                break
            } else {
                break
            }
        }

        return resultParagraphs.joinToString("\n\n").trim()
    }
}
