package com.example.domain.engine

object TextCleaner {

    private val wikiHeadingRegex = Regex("""(?m)^\s*={2,6}\s*.*?\s*={2,6}\s*$""")
    private val citationBracketRegex = Regex(
        """\[\s*(?:\d+|[a-zA-Z]|citation needed|note \d+|update|clarification needed|edit|better source needed|dead link|permanent dead link)\s*]""",
        RegexOption.IGNORE_CASE
    )
    private val markdownLinkRegex = Regex("""\[([^\]\n]+)\]\(\s*(?:https?://|ftp://|www\.)[^\s)]+\s*\)""", RegexOption.IGNORE_CASE)
    private val latexHrefRegex = Regex("""\\href\{[^}]*\}\{([^}]*)\}""")
    private val latexUrlRegex = Regex("""\\url\{[^}]*\}""")
    private val latexCommandRegex = Regex("""\\(?:cite|ref|label|emph|textbf|textit)\{([^}]*)\}""")
    private val inlineMathRegex = Regex("""\$([^$]{1,40})\$""")

    private val fullUrlRegex = Regex("""(?:https?|ftp)://\S+""", RegexOption.IGNORE_CASE)
    private val wwwUrlRegex = Regex("""\bwww\.[A-Za-z0-9.-]+\.[A-Za-z]{2,}(?:/\S*)?""", RegexOption.IGNORE_CASE)
    private val bareDomainPathRegex = Regex("""\b[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.(?:com|org|net|edu|gov|io|co|uk|de|fr|info)/\S*""", RegexOption.IGNORE_CASE)
    private val bareDomainOnlyRegex = Regex("""\b[A-Za-z0-9-]+\.(?:com|org|net|edu|gov|io)\b""", RegexOption.IGNORE_CASE)
    private val doiOrArxivRegex = Regex("""\b(?:doi\s*:\s*\S+|arXiv\s*:\s*\S+)""", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val emptyParensRegex = Regex("""\(\s*[,;:.\-]*\s*\)|\[\s*[,;:.\-]*\s*]""")

    private val multiSpaceRegex = Regex("""[ \t]{2,}""")
    private val spaceBeforePunctRegex = Regex("""\s+([,.;:!?])""")
    private val multiNewlineRegex = Regex("""\n{3,}""")

    fun stripLinksAndNoise(text: String): String {
        var result = text
            .replace("\r\n", "\n")
            .replace(markdownLinkRegex, "$1")
            .replace(latexHrefRegex, "$1")
            .replace(latexUrlRegex, "")
            .replace(latexCommandRegex, "$1")
            .replace(inlineMathRegex, "$1")
            .replace(citationBracketRegex, "")
            .replace(fullUrlRegex, "")
            .replace(wwwUrlRegex, "")
            .replace(bareDomainPathRegex, "")
            .replace(bareDomainOnlyRegex, "")
            .replace(doiOrArxivRegex, "")
            .replace(emailRegex, "")
            .replace(emptyParensRegex, "")

        result = result
            .replace(Regex("""(?m)^\s*(?:Available at|See also|Source|Sources|URL|Link|Read more)\s*:\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(spaceBeforePunctRegex, "$1")
            .replace(multiSpaceRegex, " ")
            .replace(multiNewlineRegex, "\n\n")
            .trim()

        return result
    }

    fun cleanWikiExtract(rawText: String, maxWords: Int = 1400): String {
        val cleaned = stripLinksAndNoise(
            rawText
                .replace("\r\n", "\n")
                .replace(wikiHeadingRegex, "\n")
        )

        val rawParagraphs = cleaned
            .split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { paragraph ->
                if (paragraph.isBlank()) return@filter false
                val words = paragraph.split(Regex("""\s+"""))
                val looksLikeHeading = words.size <= 7 &&
                    !paragraph.endsWith(".") &&
                    !paragraph.endsWith("!") &&
                    !paragraph.endsWith("?") &&
                    !paragraph.endsWith("\"")
                val isBoilerplate = paragraph.startsWith("See also", ignoreCase = true) ||
                    paragraph.startsWith("References", ignoreCase = true) ||
                    paragraph.startsWith("External links", ignoreCase = true) ||
                    paragraph.startsWith("Further reading", ignoreCase = true) ||
                    paragraph.startsWith("Further information", ignoreCase = true) ||
                    paragraph.startsWith("Main article", ignoreCase = true) ||
                    paragraph.startsWith("Notes", ignoreCase = true) ||
                    paragraph.startsWith("Sources", ignoreCase = true) ||
                    paragraph.startsWith("Related news", ignoreCase = true) ||
                    paragraph.startsWith("Have an opinion", ignoreCase = true) ||
                    paragraph.startsWith("Archived from", ignoreCase = true) ||
                    paragraph.startsWith("Retrieved ", ignoreCase = true) ||
                    paragraph.startsWith("Category:", ignoreCase = true)
                !looksLikeHeading && !isBoilerplate && words.size >= 8
            }

        val mergedParagraphs = mergeShortParagraphs(rawParagraphs, minParaWords = 45)
        return capToCompleteSentences(mergedParagraphs.joinToString("\n\n"), maxWords)
    }

    fun cleanGutenbergExcerpt(rawStreamText: String, maxWords: Int = 1400): String {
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

        val paragraphs = trimmedBody
            .split(Regex("""\n\s*\n"""))
            .map { para ->
                stripLinksAndNoise(para.replace('\n', ' '))
            }
            .filter { para ->
                val wordCount = countWords(para)
                wordCount >= 22 &&
                    !para.uppercase().startsWith("CHAPTER") &&
                    !para.uppercase().startsWith("CONTENTS") &&
                    !para.startsWith("Illustration", ignoreCase = true) &&
                    !para.contains("Project Gutenberg", ignoreCase = true) &&
                    !para.contains("Transcriber", ignoreCase = true)
            }

        val selected = if (paragraphs.size > 3) paragraphs.drop(1).take(24) else paragraphs.take(20)
        val merged = mergeShortParagraphs(selected, minParaWords = 50)
        return capToCompleteSentences(merged.joinToString("\n\n"), maxWords)
    }

    fun cleanArxivAbstract(rawAbstract: String): String {
        return stripLinksAndNoise(
            rawAbstract
                .replace("\r\n", "\n")
                .replace('\n', ' ')
        )
    }

    fun cleanCustomText(rawText: String, maxWords: Int = 20_000): String {
        val cleaned = stripLinksAndNoise(
            rawText
                .replace("\r\n", "\n")
                .replace(wikiHeadingRegex, "\n")
        )
        return capToCompleteSentences(cleaned, maxWords)
    }

    fun cleanLevelPassage(rawText: String, maxWords: Int = 20_000): String {
        val cleaned = stripLinksAndNoise(
            rawText
                .replace("\r\n", "\n")
                .replace(wikiHeadingRegex, "\n")
        )
        val filteredParagraphs = cleaned
            .split(Regex("""\n{2,}"""))
            .map { it.trim() }
            .filter { paragraph ->
                if (paragraph.isBlank()) return@filter false
                val isBoilerplate = paragraph.startsWith("See also", ignoreCase = true) ||
                    paragraph.startsWith("References", ignoreCase = true) ||
                    paragraph.startsWith("External links", ignoreCase = true) ||
                    paragraph.startsWith("Further reading", ignoreCase = true) ||
                    paragraph.startsWith("Further information", ignoreCase = true) ||
                    paragraph.startsWith("Bibliography", ignoreCase = true) ||
                    paragraph.startsWith("Main article", ignoreCase = true) ||
                    paragraph.startsWith("Related news", ignoreCase = true) ||
                    paragraph.startsWith("Archived from", ignoreCase = true) ||
                    paragraph.startsWith("Retrieved ", ignoreCase = true) ||
                    paragraph.startsWith("Category:", ignoreCase = true) ||
                    paragraph.equals("Notes", ignoreCase = true) ||
                    paragraph.equals("Sources", ignoreCase = true)
                !isBoilerplate
            }
        return capToCompleteSentences(filteredParagraphs.joinToString("\n\n"), maxWords)
    }

    fun countWords(text: String): Int {
        if (text.isBlank()) return 0
        return text.trim().split(Regex("""\s+""")).count { token ->
            token.any { it.isLetterOrDigit() }
        }
    }

    private fun mergeShortParagraphs(paragraphs: List<String>, minParaWords: Int): List<String> {
        if (paragraphs.size <= 1) return paragraphs
        val merged = mutableListOf<String>()
        val buffer = StringBuilder()

        for (para in paragraphs) {
            if (buffer.isEmpty()) {
                buffer.append(para)
            } else {
                val currentWords = countWords(buffer.toString())
                if (currentWords < minParaWords) {
                    buffer.append(' ').append(para)
                } else {
                    merged.add(buffer.toString())
                    buffer.clear()
                    buffer.append(para)
                }
            }
        }
        if (buffer.isNotEmpty()) {
            merged.add(buffer.toString())
        }
        return merged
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
            } else {
                // Fill remaining budget cleanly up to maxWords with complete sentences
                val sentences = para.split(Regex("""(?<=[.!?])\s+"""))
                val builder = StringBuilder()
                for (sentence in sentences) {
                    val sWords = countWords(sentence)
                    if (accumulatedWords + sWords <= maxWords || resultParagraphs.isEmpty() && builder.isEmpty()) {
                        if (builder.isNotEmpty()) builder.append(' ')
                        builder.append(sentence)
                        accumulatedWords += sWords
                    } else {
                        break
                    }
                }
                if (builder.isNotEmpty()) resultParagraphs.add(builder.toString())
                break
            }
        }

        return resultParagraphs.joinToString("\n\n").trim()
    }
}
