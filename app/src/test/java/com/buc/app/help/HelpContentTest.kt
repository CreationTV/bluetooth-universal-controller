package com.buc.app.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the help system contract from `additional prompt.md` §3 / §7 / §10:
 * every page has a guide in both levels, every guide carries an example and steps,
 * the learning center ships twelve offline courses, and search covers both.
 */
class HelpContentTest {

    @Test
    fun every_page_guide_exists_in_both_levels() {
        for (page in PageGuideId.entries) {
            val topic = HelpRepository.topic(page)
            assertTrue("缺少指南：${page.id}", topic.summary.isNotBlank())
            assertTrue("新手模式为空：${page.id}", topic.sections(HelpLevel.NOVICE).isNotEmpty())
            assertTrue("专业模式为空：${page.id}", topic.sections(HelpLevel.PRO).isNotEmpty())
        }
    }

    @Test
    fun every_guide_has_steps_and_an_example() {
        for (page in PageGuideId.entries) {
            val topic = HelpRepository.topic(page)
            // 新手模式必须能照着一步步做；专业模式以参数/规则参考为主，可只有表格与代码。
            val noviceBlocks = topic.sections(HelpLevel.NOVICE).flatMap { it.blocks }
            assertTrue(
                "${page.id} 新手模式缺少操作步骤",
                noviceBlocks.any { it.kind == HelpBlockKind.STEPS },
            )
            val all = noviceBlocks + topic.sections(HelpLevel.PRO).flatMap { it.blocks }
            assertTrue(
                "${page.id} 缺少可复制的示例（CODE 块）",
                all.any { it.kind == HelpBlockKind.CODE },
            )
            for (level in HelpLevel.entries) {
                assertTrue(
                    "${page.id}/${level.storageKey} 没有任何内容块",
                    topic.sections(level).any { it.blocks.isNotEmpty() },
                )
            }
        }
    }

    @Test
    fun guides_cover_the_required_tutorials() {
        val devices = HelpRepository.topic(PageGuideId.DEVICES).searchableText()
        assertTrue(devices.contains("HC-05"))
        assertTrue(devices.contains("NUS"))
        val console = HelpRepository.topic(PageGuideId.CONSOLE).searchableText()
        assertTrue(console.contains("LED_ON"))
        val gamepad = HelpRepository.topic(PageGuideId.GAMEPAD).searchableText()
        assertTrue(gamepad.contains("LeftY"))
        val protocol = HelpRepository.topic(PageGuideId.PROTOCOL).searchableText()
        assertTrue(protocol.contains("CRC16"))
        val safety = HelpRepository.topic(PageGuideId.SAFETY).searchableText()
        assertTrue(safety.contains("看门狗"))
        assertTrue(safety.contains("硬件急停"))
    }

    @Test
    fun devices_guide_covers_usb_serial_bridge() {
        val devices = HelpRepository.topic(PageGuideId.DEVICES)
        fun sectionText(level: HelpLevel) = devices.sections(level).joinToString("\n") { section ->
            (listOf(section.title) + section.blocks.flatMap { block ->
                listOfNotNull(block.title) + block.lines + block.pairs.flatMap { listOf(it.first, it.second) }
            }).joinToString("\n")
        }
        val novice = sectionText(HelpLevel.NOVICE)
        assertTrue("新手指南缺少 USB 转 TTL", novice.contains("USB 转 TTL"))
        assertTrue(novice.contains("CH340"))
        val pro = sectionText(HelpLevel.PRO)
        assertTrue("专业指南缺少 USB 串口参数", pro.contains("UsbSerialConfig"))
        assertTrue(pro.contains("usb-serial-for-android"))
        assertTrue(pro.contains("61221d698f71d2e4ac182e7b55ffeee17a01426ebb92e6e3c407b7c6df90f279"))
        assertTrue(HelpRepository.search("USB-TTL").any { it.kind == HelpHitKind.GUIDE && it.id == PageGuideId.DEVICES.id })
    }

    @Test
    fun learning_center_ships_twelve_courses() {
        val courses = HelpRepository.courses
        assertEquals(12, courses.size)
        assertEquals(12, courses.map { it.id }.toSet().size)
        assertEquals((1..12).toList(), courses.map { it.index }.sorted())
        for (course in courses) {
            assertTrue("课程 ${course.id} 无标题", course.title.isNotBlank())
            assertTrue("课程 ${course.id} 内容为空", course.sections.isNotEmpty())
            assertTrue("课程 ${course.id} 缺少步骤", course.sections.any { section ->
                section.blocks.any { it.kind == HelpBlockKind.STEPS }
            })
        }
    }

    @Test
    fun search_finds_protocol_and_is_empty_for_blank_query() {
        assertTrue(HelpRepository.search("   ").isEmpty())
        val crc = HelpRepository.search("CRC")
        assertTrue("搜索 CRC 没有命中协议指南", crc.any { it.kind == HelpHitKind.GUIDE && it.id == PageGuideId.PROTOCOL.id })
        assertTrue(HelpRepository.search("LED_ON").any { it.id == PageGuideId.CONSOLE.id })
        assertTrue(HelpRepository.search("PWM").any { it.kind == HelpHitKind.COURSE })
        // The limit contract keeps the UI list bounded.
        assertTrue(HelpRepository.search("的", limit = 3).size <= 3)
    }

    @Test
    fun help_state_tracks_favorites_and_course_progress() {
        val state = HelpState()
        assertFalse(state.isFavorite("devices"))
        assertFalse(state.isCourseDone("uart"))
        val updated = state.copy(favorites = setOf("devices"), completedCourses = setOf("uart", "led"))
        assertTrue(updated.isFavorite("devices"))
        assertTrue(updated.isCourseDone("led"))
        assertEquals("2 / 12", updated.courseProgressText)
        assertNotNull(HelpLevel.fromStorage("pro"))
        assertEquals(HelpLevel.PRO, HelpLevel.fromStorage("pro"))
        assertEquals(HelpLevel.NOVICE, HelpLevel.fromStorage("unknown"))
    }
}
