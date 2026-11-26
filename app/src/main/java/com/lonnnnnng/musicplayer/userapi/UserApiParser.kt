package com.lonnnnnng.musicplayer.userapi

object UserApiParser {
    private val headerRegex = Regex("""^/\*[\s\S]+?\*/""")
    private val infoRegex = Regex("""^\s?\*\s?@(\w+)\s(.+)$""")

    fun parse(rawScript: String): UserApiScript {
        val header = headerRegex.find(rawScript)?.value
            ?: error("Invalid LX user api script: missing metadata comment")
        val info = header.lineSequence()
            .mapNotNull { line ->
                val match = infoRegex.find(line) ?: return@mapNotNull null
                match.groupValues[1] to match.groupValues[2].trim()
            }
            .toMap()

        return UserApiScript(
            id = "user_api_${System.currentTimeMillis()}",
            name = info["name"].orEmpty().ifBlank { "Imported LX Source" }.take(24),
            description = info["description"].orEmpty().take(36),
            version = info["version"]?.take(36),
            author = info["author"]?.take(56),
            homepage = info["homepage"]?.take(1024),
            rawScript = rawScript,
        )
    }
}

