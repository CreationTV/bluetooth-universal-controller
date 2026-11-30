package com.buc.app.help

/**
 * Help system models (additional spec §5/§9).
 *
 * Every page owns a guide. A guide is written twice — once for a complete beginner and once for an
 * engineer — and both variants describe the same feature so switching modes can never contradict
 * the real UI.
 */

/** Pages that expose a "?" entry. The id is stable and used by navigation + persistence. */
enum class PageGuideId(val id: String, val title: String) {
    DEVICES("devices", "设备扫描与蓝牙连接"),
    CONSOLE("console", "串口控制台"),
    GAMEPAD("gamepad", "虚拟双摇杆手柄"),
    LAYOUT_EDITOR("layout_editor", "手柄布局编辑器"),
    MAPPING_EDITOR("mapping_editor", "指令映射编辑器"),
    COMMANDS("commands", "指令库"),
    MACROS("macros", "指令宏"),
    MONITOR("monitor", "通信监视器"),
    SETTINGS("settings", "设备配置"),
    PROTOCOL("protocol", "通信协议设置"),
    SAFETY("safety", "安全与急停"),
    ;

    companion object {
        fun fromId(id: String?): PageGuideId? = entries.firstOrNull { it.id == id }
    }
}

/** Novice mode is the default for first-run users (spec §9.1). */
enum class HelpLevel(val storageKey: String, val label: String) {
    NOVICE("novice", "新手模式"),
    PRO("pro", "专业模式"),
    ;

    companion object {
        fun fromStorage(raw: String?): HelpLevel =
            entries.firstOrNull { it.storageKey == raw } ?: NOVICE
    }
}

/** How a single content block is rendered. */
enum class HelpBlockKind {
    PARAGRAPH,
    BULLETS,
    STEPS,
    CODE,
    GLOSSARY,
    WARNING,
    TIP,
    NOTE,
}

/**
 * One piece of help content. [pairs] is used by [HelpBlockKind.GLOSSARY] (term -> plain-language
 * meaning); every other kind renders [lines].
 */
data class HelpBlock(
    val kind: HelpBlockKind,
    val title: String? = null,
    val lines: List<String> = emptyList(),
    val pairs: List<Pair<String, String>> = emptyList(),
)

/** A chapter of a guide. Advanced sections are collapsed by default (spec §4.3). */
data class HelpSection(
    val title: String,
    val blocks: List<HelpBlock>,
    val advanced: Boolean = false,
)

/** A page guide with both explanation levels (spec §9.4). */
data class HelpTopic(
    val page: PageGuideId,
    val summary: String,
    val novice: List<HelpSection>,
    val professional: List<HelpSection>,
) {
    val title: String get() = page.title

    fun sections(level: HelpLevel): List<HelpSection> =
        if (level == HelpLevel.NOVICE) novice else professional

    /** Everything searchable for this topic, used by the search screen and tests. */
    fun searchableText(): String = buildString {
        append(page.title).append(' ').append(summary)
        for (section in novice + professional) {
            append(' ').append(section.title)
            for (block in section.blocks) {
                block.title?.let { append(' ').append(it) }
                block.lines.forEach { append(' ').append(it) }
                block.pairs.forEach { (term, meaning) -> append(' ').append(term).append(' ').append(meaning) }
            }
        }
    }
}

/** Offline course of the newcomer learning centre (spec §5). */
data class HelpCourse(
    val id: String,
    val index: Int,
    val title: String,
    val summary: String,
    val sections: List<HelpSection>,
) {
    fun searchableText(): String = buildString {
        append(title).append(' ').append(summary)
        for (section in sections) {
            append(' ').append(section.title)
            for (block in section.blocks) {
                block.title?.let { append(' ').append(it) }
                block.lines.forEach { append(' ').append(it) }
                block.pairs.forEach { (term, meaning) -> append(' ').append(term).append(' ').append(meaning) }
            }
        }
    }
}

enum class HelpHitKind { GUIDE, COURSE }

/** One search result; [snippet] quotes the first matching line. */
data class HelpHit(
    val kind: HelpHitKind,
    val id: String,
    val title: String,
    val snippet: String,
)

/** Small builders keep the content files readable. */
internal fun para(vararg lines: String) = HelpBlock(HelpBlockKind.PARAGRAPH, lines = lines.toList())

internal fun bullets(title: String? = null, vararg lines: String) =
    HelpBlock(HelpBlockKind.BULLETS, title = title, lines = lines.toList())

internal fun steps(title: String? = null, vararg lines: String) =
    HelpBlock(HelpBlockKind.STEPS, title = title, lines = lines.toList())

internal fun code(title: String? = null, vararg lines: String) =
    HelpBlock(HelpBlockKind.CODE, title = title, lines = lines.toList())

internal fun glossary(title: String, vararg pairs: Pair<String, String>) =
    HelpBlock(HelpBlockKind.GLOSSARY, title = title, pairs = pairs.toList())

internal fun warning(vararg lines: String) = HelpBlock(HelpBlockKind.WARNING, lines = lines.toList())

internal fun tip(vararg lines: String) = HelpBlock(HelpBlockKind.TIP, lines = lines.toList())

internal fun note(vararg lines: String) = HelpBlock(HelpBlockKind.NOTE, lines = lines.toList())

internal fun sec(title: String, vararg blocks: HelpBlock) =
    HelpSection(title = title, blocks = blocks.toList())

/** Same as [sec] but collapsed by default in the guide UI (spec §5 进阶折叠). */
internal fun secAdvanced(title: String, vararg blocks: HelpBlock) =
    HelpSection(title = title, blocks = blocks.toList(), advanced = true)
