package com.buc.app.help

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.buc.app.di.AppContainer
import com.buc.app.ui.common.BucCard
import com.buc.app.ui.common.BucScreen
import com.buc.app.ui.common.EmptyHint
import com.buc.app.ui.common.SectionTitle
import com.buc.app.ui.theme.BucCyan
import com.buc.app.ui.theme.BucOutline
import com.buc.app.ui.theme.BucSurface
import com.buc.app.ui.theme.BucSurfaceVariant
import com.buc.app.ui.theme.BucText
import com.buc.app.ui.theme.BucTextDim
import com.buc.app.ui.theme.BucTextMuted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map

/** Owns the help level, favourites, course progress and the search query. */
class HelpViewModel(private val container: AppContainer) : ViewModel() {

    val level = MutableStateFlow(HelpLevel.NOVICE)

    val favorites: StateFlow<Set<String>> = container.preferences.helpFavorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val completedCourses: StateFlow<Set<String>> = container.preferences.helpCourseProgress
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val query = MutableStateFlow("")

    val results: StateFlow<List<HelpHit>> = query
        .map { q -> if (q.isBlank()) emptyList() else HelpRepository.search(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            container.preferences.helpMode.collect { raw ->
                level.value = HelpLevel.fromStorage(raw)
            }
        }
    }

    /** Switching mode only changes what is displayed; no device state is touched (spec §9.3). */
    fun setLevel(next: HelpLevel) {
        level.value = next
        viewModelScope.launch { container.preferences.setHelpMode(next.storageKey) }
    }

    fun toggleFavorite(id: String) {
        viewModelScope.launch { container.preferences.toggleHelpFavorite(id) }
    }

    fun setCourseDone(id: String, done: Boolean) {
        viewModelScope.launch { container.preferences.setCourseDone(id, done) }
    }

    fun setQuery(text: String) {
        query.value = text
    }
}

// ---------------------------------------------------------------- page guide

@Composable
fun PageGuideScreen(
    viewModel: HelpViewModel,
    page: PageGuideId,
    onBack: () -> Unit,
) {
    val topic = remember(page) { HelpRepository.topic(page) }
    val level by viewModel.level.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val expanded = remember { mutableStateOf<Set<Int>>(emptySet()) }
    val sections = topic.sections(level)

    BucScreen(
        title = topic.title,
        subtitle = "使用指南 · ${level.label}",
        actions = {
            HelpButton(label = if (topic.page.id in favorites) "★" else "☆") {
                viewModel.toggleFavorite(topic.page.id)
            }
            TextButton(onClick = onBack) { Text("关闭", color = BucTextMuted) }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                BucCard {
                    Text(topic.summary, color = BucText, fontSize = 13.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(10.dp))
                    HelpLevelChips(current = level, onSelect = viewModel::setLevel)
                }
            }

            items(sections.size) { index ->
                val section = sections[index]
                if (section.advanced && index !in expanded.value) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(BucSurface)
                            .border(1.dp, BucOutline, RoundedCornerShape(10.dp))
                            .clickable { expanded.value = expanded.value + index }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("进阶设置 · ${section.title}", color = BucTextMuted, fontSize = 12.5.sp)
                        Text("展开", color = BucCyan, fontSize = 12.sp)
                    }
                } else {
                    BucCard {
                        Text(section.title, color = BucText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        section.blocks.forEach { block ->
                            HelpBlockView(block)
                        }
                        if (section.advanced) {
                            TextButton(onClick = { expanded.value = expanded.value - index }) {
                                Text("收起进阶", color = BucTextDim, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------- help centre

@Composable
fun HelpCenterScreen(
    viewModel: HelpViewModel,
    onBack: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenGuide: (PageGuideId) -> Unit,
    onSearch: () -> Unit,
) {
    val level by viewModel.level.collectAsState()
    val completed by viewModel.completedCourses.collectAsState()
    val courses = remember { HelpRepository.courses }
    val topics = remember { HelpRepository.topics }

    BucScreen(
        title = "帮助与学习",
        subtitle = "离线可读 · 已学 ${completed.size}/${courses.size} 门课",
        actions = { TextButton(onClick = onBack) { Text("返回", color = BucTextMuted) } },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                BucCard {
                    Text("新手学习中心", color = BucText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "12 门课，从「单片机是什么」到「用手柄控制机器人」。没有网络也能看。",
                        color = BucTextMuted,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    HelpLevelChips(current = level, onSelect = viewModel::setLevel)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HelpLink("搜索指南") { onSearch() }
                        HelpLink("当前页面指南") { onOpenGuide(PageGuideId.DEVICES) }
                    }
                }
            }

            item { SectionTitle("课程", "${completed.size}/${courses.size}") }
            items(courses, key = { it.id }) { course ->
                val done = course.id in completed
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BucSurface)
                        .border(1.dp, BucOutline, RoundedCornerShape(12.dp))
                        .clickable { onOpenCourse(course.id) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (done) BucCyan.copy(alpha = 0.2f) else BucSurfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (done) "✓" else course.index.toString(),
                            color = if (done) BucCyan else BucTextMuted,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(course.title, color = BucText, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text(course.summary, color = BucTextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                    Text("›", color = BucTextDim, fontSize = 18.sp)
                }
            }

            item { SectionTitle("页面指南", "共 ${topics.size} 页") }
            items(topics, key = { it.page.id }) { topic ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BucSurface)
                        .border(1.dp, BucOutline, RoundedCornerShape(12.dp))
                        .clickable { onOpenGuide(topic.page) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(topic.title, color = BucText, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text(topic.summary, color = BucTextMuted, fontSize = 11.5.sp, lineHeight = 16.sp)
                    }
                    Text("?", color = BucCyan, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ------------------------------------------------------------------- search

@Composable
fun HelpSearchScreen(
    viewModel: HelpViewModel,
    onBack: () -> Unit,
    onOpenGuide: (PageGuideId) -> Unit,
    onOpenCourse: (String) -> Unit,
) {
    val query by viewModel.query.collectAsState()
    val results by viewModel.results.collectAsState()

    BucScreen(
        title = "搜索帮助",
        subtitle = "搜索术语、步骤或示例",
        actions = { TextButton(onClick = onBack) { Text("返回", color = BucTextMuted) } },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                placeholder = { Text("例如：CRC、UUID、波特率、死区", color = BucTextDim, fontSize = 13.sp) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
            )
            Spacer(Modifier.height(10.dp))
            when {
                query.isBlank() -> EmptyHint("输入关键词开始搜索")
                results.isEmpty() -> EmptyHint("没有找到相关内容，换一个词试试")
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results.size) { index ->
                        val hit = results[index]
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(BucSurface)
                                .border(1.dp, BucOutline, RoundedCornerShape(12.dp))
                                .clickable {
                                    when (hit.kind) {
                                        HelpHitKind.GUIDE -> PageGuideId.fromId(hit.id)?.let(onOpenGuide)
                                        HelpHitKind.COURSE -> onOpenCourse(hit.id)
                                    }
                                }
                                .padding(12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (hit.kind == HelpHitKind.GUIDE) "指南" else "课程",
                                    color = BucCyan,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(BucCyan.copy(alpha = 0.12f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(hit.title, color = BucText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(hit.snippet, color = BucTextMuted, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ courses

@Composable
fun HelpCourseScreen(
    viewModel: HelpViewModel,
    courseId: String,
    onBack: () -> Unit,
) {
    val course = remember(courseId) { HelpRepository.course(courseId) }
    if (course == null) {
        BucScreen(title = "课程", actions = { TextButton(onClick = onBack) { Text("返回") } }) {
            EmptyHint("找不到该课程")
        }
        return
    }
    val completed by viewModel.completedCourses.collectAsState()
    val done = course.id in completed

    BucScreen(
        title = "第 ${course.index} 课",
        subtitle = course.title,
        actions = {
            HelpButton(label = if (done) "✓" else "○") {
                viewModel.setCourseDone(course.id, !done)
            }
            TextButton(onClick = onBack) { Text("返回", color = BucTextMuted) }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
        ) {
            item {
                BucCard {
                    Text(course.title, color = BucText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(course.summary, color = BucTextMuted, fontSize = 12.5.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HelpLink(if (done) "标记为未学" else "标记为已学") {
                            viewModel.setCourseDone(course.id, !done)
                        }
                    }
                }
            }
            items(course.sections.size) { index ->
                val section = course.sections[index]
                BucCard {
                    Text(section.title, color = BucText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    section.blocks.forEach { block -> HelpBlockView(block) }
                }
            }
        }
    }
}
