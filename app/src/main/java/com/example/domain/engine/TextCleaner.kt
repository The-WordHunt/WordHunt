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

    private val droppedWikiSectionTitleRegex = Regex(
        """^(?:cast|main\s+cast|voice\s+cast|supporting\s+cast|recurring\s+cast|starring|characters|track\s+listing|tracklist|discography|filmography|videography|bibliography|selected\s+works|works|publications|awards(?:\s+and\s+nominations)?|accolades|honors|honours|chart\s+performance|charts|weekly\s+charts|year-end\s+charts|certifications|release\s+history|personnel|credits|production\s+credits|see\s+also|references|external\s+links|further\s+reading|further\s+information|notes|sources|footnotes|citations|gallery|citations\s+and\s+notes|explanatory\s+notes)$""",
        RegexOption.IGNORE_CASE
    )
    private val bulletOrListLineRegex = Regex("""^\s*(?:[-*•·▪◦]|(?:\d{1,3}[.)]))\s+""")
    private val castLineRegex = Regex("""^[A-Z][A-Za-z.'\- ]{1,35}\s+(?:as|—|-|:)\s+[A-Z].*$""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val htmlBlockBreakRegex = Regex("""(?i)<\s*/?(?:p|div|br|li|h[1-6]|blockquote)\b[^>]*>""")
    private val htmlScriptStyleRegex = Regex("""(?is)<(?:script|style|figure|figcaption)[^>]*>.*?</(?:script|style|figure|figcaption)>""")

    fun stripHtmlToPlainText(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val withoutScripts = rawHtml
            .replace(htmlScriptStyleRegex, " ")
            .replace(htmlBlockBreakRegex, "\n\n")
            .replace(htmlTagRegex, " ")
        val decoded = withoutScripts
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&rsquo;", "'")
            .replace("&lsquo;", "'")
            .replace("&rdquo;", "\"")
            .replace("&ldquo;", "\"")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&hellip;", "...")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("""&#\d+;""")) { match ->
                val code = match.value.removePrefix("&#").removeSuffix(";").toIntOrNull()
                if (code != null && code in 32..126) code.toChar().toString() else " "
            }
        return stripLinksAndNoise(decoded)
    }

    private val inlineNewsCtaRegex = Regex(
        """(?i)(?:\s*(?:Continue reading(?:\s+the\s+main\s+story)?|Read more(?:\s+here)?|Click here to read more)(?:\.\.\.|…)?\s*)+$"""
    )

    private val parentheticalPhotoCreditRegex = Regex(
        """(?i)\s*[\[(]\s*(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic|video|credit|courtesy(?:\s+of)?)(?:\s+(?:by|credit|courtesy))?\s*[:/\-–—]\s*[^\])\n]{2,120}\s*[\])]"""
    )
    private val agencyTokenPattern =
        """(?:Getty(?:\s+Images)?|AP(?:\s+Photo)?|Reuters|AFP|CNN|BBC|NPR|EPA|Shutterstock|Alamy|PA(?:\s+Media)?|Corbis|Anadolu|File(?:\s+photo)?|Handout|Staff)"""
    private val inlineSlashCreditRegex = Regex(
        """(?i)(?:^|(?<=\s)|(?<=[.!?]\s))(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic)\s*/\s*[^.!?\n,;]{2,80}?(?=\s+[A-Z][a-z]|\s*$|\s*[.!?])"""
    )
    private val leadingPhotoCreditPrefixRegex = Regex(
        """(?i)^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic)(?:\s+credit|\s+by\s+[A-Za-z .'\-]{2,45}|\s*[:/\-–—])\s*|(?:credit|courtesy(?:\s+of)?)\s*[:/\-–—]\s*)(?:[^.!?\n]{1,100}?)(?:\.(?=\s|$)|$)"""
    )
    private val leadingShortCreditLabelRegex = Regex(
        """(?i)^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration)\s*[:/]\s*[A-Za-z0-9 .,'&/\-]{2,60}|$agencyTokenPattern\s*/\s*(?:$agencyTokenPattern|[A-Za-z .'\-]{2,35}))(?:\s+|$)"""
    )
    private val trailingPhotoCreditRegex = Regex(
        """(?i)(?:\s*(?:—|–|-|\||•|·)\s*|\s+)(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration)(?:\s+credit|\s+by)?\s*[:/\-–—]\s*[^.!?\n]{2,100}|courtesy(?:\s+of)?\s+[^.!?\n]{2,80}|(?:AP\s+Photo|Getty\s+Images|AFP/Getty(?:\s+Images)?|Reuters/File|CNN/File)(?:\s*/\s*[^.!?\n]{2,40})?)\.?$"""
    )
    private val standalonePhotoCreditLineRegex = Regex(
        """(?i)^\s*(?:(?:file\s+)?(?:photograph|photo|image|picture|illustration|graphic|video|credit|courtesy(?:\s+of)?)(?:\s+by|\s+credit)?\s*[:/\-–—]\s*[^.!?\n]{1,100}\.?|(?:AP\s+Photo|Getty\s+Images|Reuters|AFP|CNN|BBC|NPR|Shutterstock|Alamy)(?:\s*[/\-–—]\s*[A-Za-z0-9 .,'&/\-]+)+\.?)\s*$"""
    )

    fun stripPhotoCredits(text: String): String {
        if (text.isBlank()) return ""
        val paragraphs = text.split(Regex("""\n{2,}"""))
            .mapNotNull { rawPara ->
                var para = rawPara.replace('\n', ' ').replace(multiSpaceRegex, " ").trim()
                if (para.isEmpty()) return@mapNotNull null

                if (standalonePhotoCreditLineRegex.matches(para) && countWords(para) <= 18) {
                    return@mapNotNull null
                }

                // Strip parenthetical credits, slash credits like "Photograph/CNN", and leading/trailing credit clauses
                para = para
                    .replace(parentheticalPhotoCreditRegex, "")
                    .replace(inlineSlashCreditRegex, "")
                    .replace(leadingPhotoCreditPrefixRegex, "")
                    .replace(leadingShortCreditLabelRegex, "")
                    .replace(trailingPhotoCreditRegex, "")
                    .replace(emptyParensRegex, "")
                    .replace(spaceBeforePunctRegex, "$1")
                    .replace(multiSpaceRegex, " ")
                    .trim()

                // Run one extra pass in case two credits were stacked (e.g. "Photograph/CNN Photo by X.")
                para = para
                    .replace(leadingPhotoCreditPrefixRegex, "")
                    .replace(leadingShortCreditLabelRegex, "")
                    .replace(trailingPhotoCreditRegex, "")
                    .replace(Regex("""^\s*[,;:.|•\-–—]+\s*"""), "")
                    .replace(spaceBeforePunctRegex, "$1")
                    .replace(multiSpaceRegex, " ")
                    .trim()

                if (para.isBlank() || (standalonePhotoCreditLineRegex.matches(para) && countWords(para) <= 18)) {
                    null
                } else {
                    para
                }
            }
        return paragraphs.joinToString("\n\n").trim()
    }

    fun cleanNewsSummaryOrArticle(rawHtmlOrText: String, maxWords: Int = 1400): String {
        val plain = stripHtmlToPlainText(rawHtmlOrText)
        val paragraphs = plain
            .split(Regex("""\n{2,}"""))
            .mapNotNull { raw ->
                val noCta = raw.replace('\n', ' ')
                    .replace(multiSpaceRegex, " ")
                    .replace(inlineNewsCtaRegex, "")
                    .trim()
                val cleaned = stripPhotoCredits(noCta)
                cleaned.takeIf { it.isNotBlank() }
            }
            .filter { para ->
                val wc = countWords(para)
                val isBoilerplate = para.startsWith("Continue reading", ignoreCase = true) ||
                    para.startsWith("Read more", ignoreCase = true) ||
                    para.startsWith("Sign up for", ignoreCase = true) ||
                    para.startsWith("Subscribe ", ignoreCase = true) ||
                    para.startsWith("Photograph:", ignoreCase = true) ||
                    para.startsWith("Photograph/", ignoreCase = true) ||
                    para.startsWith("Photo:", ignoreCase = true) ||
                    para.startsWith("Photo/", ignoreCase = true) ||
                    para.startsWith("Photo by", ignoreCase = true) ||
                    para.startsWith("Image credit", ignoreCase = true) ||
                    para.startsWith("Image:", ignoreCase = true) ||
                    para.startsWith("Courtesy of", ignoreCase = true) ||
                    (para.contains("newsletter", ignoreCase = true) && wc < 30)
                wc >= 10 && !isBoilerplate
            }
        val merged = mergeShortParagraphs(paragraphs, minParaWords = 40)
        return capToCompleteSentences(merged.joinToString("\n\n"), maxWords)
    }

    fun cleanWikiExtract(rawText: String, maxWords: Int = 1400): String {
        val normalized = rawText.replace("\r\n", "\n")
        val lines = normalized.lines()
        val keptProseLines = mutableListOf<String>()
        var skippingSection = false

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                if (!skippingSection && keptProseLines.lastOrNull()?.isNotEmpty() == true) {
                    keptProseLines.add("")
                }
                continue
            }

            // Detect explicit MediaWiki heading markers (== Heading ==) when exsectionformat=wiki is used
            val headingMatch = Regex("""^={2,6}\s*(.*?)\s*={2,6}$""").matchEntire(trimmed)
            if (headingMatch != null) {
                val title = headingMatch.groupValues[1].trim()
                skippingSection = droppedWikiSectionTitleRegex.matches(title)
                if (!skippingSection && keptProseLines.lastOrNull()?.isNotEmpty() == true) {
                    keptProseLines.add("")
                }
                continue
            }

            if (skippingSection) continue

            // Fallback check for plain headings (e.g. custom pasted wiki text without ==)
            if (droppedWikiSectionTitleRegex.matches(trimmed)) {
                skippingSection = true
                continue
            }

            // Skip bullet items, table-like rows, and cast-style "Actor as Role" lines
            if (bulletOrListLineRegex.containsMatchIn(trimmed) ||
                castLineRegex.matches(trimmed) ||
                trimmed.startsWith("|") ||
                trimmed.startsWith("!")
            ) {
                continue
            }

            keptProseLines.add(trimmed)
        }

        val cleaned = stripLinksAndNoise(keptProseLines.joinToString("\n"))

        val rawParagraphs = cleaned
            .split(Regex("""\n{2,}"""))
            .map { block ->
                // Strip any residual short heading lines inside a paragraph block
                val proseLines = block.lines()
                    .map { it.trim() }
                    .filter { line ->
                        if (line.isBlank()) return@filter false
                        val words = line.split(Regex("""\s+"""))
                        val looksLikeInlineHeading = words.size <= 6 &&
                            !line.endsWith(".") &&
                            !line.endsWith("!") &&
                            !line.endsWith("?") &&
                            !line.endsWith("\"") &&
                            !line.endsWith("”") &&
                            !line.endsWith(",") &&
                            !line.endsWith(";")
                        !looksLikeInlineHeading && !droppedWikiSectionTitleRegex.matches(line)
                    }
                proseLines.joinToString(" ").replace(multiSpaceRegex, " ").trim()
            }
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
                !looksLikeHeading && !isBoilerplate && words.size >= 10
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
        var count = 0
        var inToken = false
        var tokenHasAlnum = false
        for (i in 0 until text.length) {
            val ch = text[i]
            if (ch.isWhitespace()) {
                if (inToken && tokenHasAlnum) count++
                inToken = false
                tokenHasAlnum = false
            } else {
                inToken = true
                if (!tokenHasAlnum && ch.isLetterOrDigit()) {
                    tokenHasAlnum = true
                }
            }
        }
        if (inToken && tokenHasAlnum) count++
        return count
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

    fun capToCompleteSentences(text: String, maxWords: Int): String {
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
