package com.buc.app.help

/**
 * Read-only access to the bundled help content plus search.
 *
 * The content is compiled into the APK (spec §6.9: offline by default) and is never fetched at
 * runtime, so the help centre works with no network and no Bluetooth connection.
 */
object HelpRepository {

    val topics: List<HelpTopic> = listOf(
        HandbookConnection.devices,
        HandbookConnection.console,
        HandbookControl.gamepad,
        HandbookControl.layoutEditor,
        HandbookControl.mappingEditor,
        HandbookControl.commands,
        HandbookControl.macros,
        HandbookSupport.monitor,
        HandbookSupport.settings,
        HandbookSupport.protocol,
        HandbookSupport.safety,
    )

    val courses: List<HelpCourse> = CourseCatalog.courses

    fun topic(id: PageGuideId): HelpTopic =
        topics.firstOrNull { it.page == id } ?: error("缺少页面指南：${id.id}")

    fun course(id: String): HelpCourse? = courses.firstOrNull { it.id == id }

    /**
     * Case-insensitive substring search over every section of every guide and course.
     *
     * The title is searched first so a topic that matches by name always ranks above a topic that
     * merely mentions the word inside an example.
     */
    fun search(query: String, limit: Int = 30): List<HelpHit> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val hits = mutableListOf<Pair<Int, HelpHit>>()

        fun scan(kind: HelpHitKind, id: String, title: String, sections: List<HelpSection>) {
            var best = -1
            var snippet = ""
            for (section in sections) {
                for (block in section.blocks) {
                    val candidates = buildList {
                        block.title?.let(::add)
                        addAll(block.lines)
                        block.pairs.forEach { (term, meaning) -> add("$term：$meaning") }
                    }
                    for (line in candidates) {
                        val lower = line.lowercase()
                        if (!lower.contains(needle)) continue
                        val score = if (lower.startsWith(needle)) 2 else 1
                        if (score > best) {
                            best = score
                            snippet = trimSnippet(line, needle)
                        }
                    }
                }
            }
            if (title.lowercase().contains(needle)) {
                best = 3
                if (snippet.isEmpty()) snippet = "与「$title」相关"
            }
            if (best >= 0) hits += best to HelpHit(kind, id, title, snippet)
        }

        for (topic in topics) {
            scan(HelpHitKind.GUIDE, topic.page.id, topic.title, topic.novice + topic.professional)
        }
        for (course in courses) {
            scan(HelpHitKind.COURSE, course.id, course.title, course.sections)
        }
        return hits
            .sortedByDescending { it.first }
            .map { it.second }
            .distinctBy { it.kind to it.id }
            .take(limit)
    }

    /** Snippet around the first occurrence so a long paragraph stays readable. */
    private fun trimSnippet(line: String, needle: String, radius: Int = 22): String {
        val index = line.lowercase().indexOf(needle)
        if (index < 0) return line.take(80)
        val start = (index - radius).coerceAtLeast(0)
        val end = (index + needle.length + radius).coerceAtMost(line.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < line.length) "…" else ""
        return prefix + line.substring(start, end) + suffix
    }
}

/** Persisted help state is stored through [com.buc.app.data.prefs.AppPreferences]; this is the
 *  in-memory contract used by tests and the ViewModel. */
data class HelpState(
    val level: HelpLevel = HelpLevel.NOVICE,
    val favorites: Set<String> = emptySet(),
    val completedCourses: Set<String> = emptySet(),
) {
    fun isFavorite(id: String): Boolean = id in favorites
    fun isCourseDone(id: String): Boolean = id in completedCourses
    val courseProgressText: String
        get() = "${completedCourses.size} / ${HelpRepository.courses.size}"
}
