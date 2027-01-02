package com.github.avbox.osc.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.TmdbEpisode
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.EpisodeMatcher
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.LocalSheetDismiss
import com.github.avbox.osc.ui.theme.filterChipColors
import com.github.avbox.osc.util.TmdbImages

private const val EpisodeSheetHeightFraction = 0.6f

// 内嵌选集与“全部”弹窗共用的尺寸 / 分页口径，保证两处格子视觉对齐
private const val EpisodePageSize = 20
private const val EpisodeGridColumns = 4
private val EpisodeRowInset = 16.dp
private val EpisodeGridGap = 8.dp
private val EpisodeChipHeight = 40.dp

// 宽屏（平板 / 折叠屏 / 横屏分栏）按目标卡宽自动增加一屏可见数量；手机端由最小列数保底，效果与固定列数一致
private val EpisodePosterTargetWidth = 200.dp
private const val EpisodePosterMinColumns = 2
private const val EpisodePosterMaxColumns = 6
private val EpisodeTextTargetWidth = 76.dp
private const val EpisodeTextMaxColumns = 10

@Composable
internal fun EpisodeRow(
    vm: DetailViewModel,
    info: VodInfo,
    episodes: List<VodInfo.VodSeries>,
    playIndex: Int,
    currentFlag: String?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitleIcon(painterResource(R.drawable.ic_detail_episodes))
            Text(
                text = stringResource(R.string.detail_episodes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            PillAction(
                iconRes = if (info.reverseSort) {
                    R.drawable.ic_episode_order_asc
                } else {
                    R.drawable.ic_episode_reverse
                },
                text = stringResource(if (info.reverseSort) R.string.detail_order_asc else R.string.detail_order_desc),
                onClick = { vm.toggleReverse() },
            )
            Spacer(Modifier.width(2.dp))
            PillAction(
                iconRes = R.drawable.ic_episode_grid_all,
                text = stringResource(R.string.common_all),
                onClick = { vm.showEpisodeSheet() },
            )
        }
        val listState = rememberLazyListState()
        var prevReverseSort by remember { mutableStateOf(info.reverseSort) }
        val seasonHint = remember(info.name, currentFlag) {
            vm.seasonHintFor(info.name, currentFlag)
        }
        val episodeNumbers = remember(episodes, info.reverseSort) {
            episodes.map { EpisodeMatcher.extractEpisodeNumber(it.name) }
        }
        val episodeMeta = rememberEpisodeMeta(
            vm,
            info.name,
            info.en,
            info.year,
            episodes.size,
            seasonHint,
            episodeNumbers,
            info.reverseSort,
        )
        val thumbnails = !episodeMeta.isNullOrEmpty()
        LaunchedEffect(playIndex, currentFlag, episodes.size, info.reverseSort) {
            if (episodes.isEmpty()) return@LaunchedEffect
            val reverseChanged = info.reverseSort != prevReverseSort
            prevReverseSort = info.reverseSort
            if (reverseChanged) {
                listState.scrollToItem(0)
            } else if (playIndex >= 0) {
                listState.scrollToItem(minOf(playIndex, episodes.size - 1))
            }
        }
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 用 dp 数值计算列数：手机端由最小列数保底（文字 4 列、剧照 2 列），与固定列数完全一致；
            // 平板 / 折叠屏等宽屏按目标卡宽自动增加一屏可见数量，避免卡片被拉得过宽。
            val widthDp = maxWidth.value
            val insetDp = EpisodeRowInset.value
            val gapDp = EpisodeGridGap.value
            val contentWidthDp = widthDp - insetDp * 2f

            val textColumns = maxOf(
                EpisodeGridColumns,
                ((contentWidthDp + gapDp) / (EpisodeTextTargetWidth.value + gapDp)).toInt(),
            ).coerceAtMost(EpisodeTextMaxColumns)
            val textCardWidth =
                ((contentWidthDp - gapDp * (textColumns - 1)) / textColumns).dp

            val posterColumns = maxOf(
                EpisodePosterMinColumns,
                ((contentWidthDp + gapDp) / (EpisodePosterTargetWidth.value + gapDp)).toInt(),
            ).coerceAtMost(EpisodePosterMaxColumns)
            val posterCardWidth =
                ((contentWidthDp - gapDp * (posterColumns - 1)) / posterColumns).dp
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = EpisodeRowInset),
                horizontalArrangement = Arrangement.spacedBy(EpisodeGridGap),
            ) {
                itemsIndexed(episodes) { index, ep ->
                    if (thumbnails) {
                        EpisodeCard(
                            cardWidth = posterCardWidth,
                            name = ep.name ?: (index + 1).toString(),
                            episodeNumber = episodeNumbers.getOrNull(index)?.takeIf { it > 0 } ?: (index + 1),
                            episode = episodeMeta?.getOrNull(index),
                            selected = index == playIndex,
                            onClick = { vm.onEpisodeClick(index) },
                        )
                    } else {
                        EpisodeGridChip(
                            text = ep.name ?: (index + 1).toString(),
                            selected = index == playIndex,
                            onClick = { vm.onEpisodeClick(index) },
                            modifier = Modifier.width(textCardWidth),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberEpisodeMeta(
    vm: DetailViewModel,
    name: String?,
    altName: String?,
    year: Int,
    episodeCount: Int,
    seasonHint: Int?,
    episodeNumbers: List<Int>,
    reversed: Boolean,
): List<TmdbEpisode>? {
    val enabled = !name.isNullOrBlank() && episodeCount > 0
    val sourceOrder = remember(episodeNumbers, reversed) {
        if (reversed) episodeNumbers.reversed() else episodeNumbers
    }
    val epoch by TmdbImages.configEpoch.collectAsState()
    LaunchedEffect(vm, name, altName, year, episodeCount, seasonHint, sourceOrder, epoch) {
        vm.ensureTmdbEpisodeMeta(name, altName, year, episodeCount, seasonHint, sourceOrder)
    }
    val meta by vm.tmdbEpisodeMeta.collectAsState()
    if (!enabled) return null
    return if (reversed) meta?.asReversed() else meta
}

@Composable
private fun EpisodeCard(
    cardWidth: Dp,
    name: String,
    episodeNumber: Int,
    episode: TmdbEpisode?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val stillPath = episode?.stillPath.orEmpty()
    val title = episode?.name?.takeIf { it.isNotBlank() } ?: name
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(detailCardColor())
                .then(
                    if (selected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (stillPath.isNotEmpty()) {
                AsyncImage(
                    model = TmdbImages.stillUrl(stillPath),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(
                text = episodeNumber.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeGridChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier.height(EpisodeChipHeight),
        label = {
            Text(
                text = text,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        contentPadding = PaddingValues(horizontal = 6.dp),
        shape = RoundedCornerShape(12.dp),
        colors = MaterialTheme.colorScheme.filterChipColors(),
    )
}

@Composable
private fun PillAction(iconRes: Int, text: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeSheet(vm: DetailViewModel, slideFromEnd: Boolean, showQuality: Boolean) {
    val vodUi by vm.vodUi.collectAsState()
    val show by vm.episodeSheet.collectAsState()
    if (!show) return
    val info = vodUi?.info ?: return
    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val qualityOptions by vm.qualityOptions.collectAsState()
    val qualitySelected by vm.qualitySelected.collectAsState()

    // 真正分页：每页固定 EpisodePageSize 集，分组标签互不重叠（1-20 / 21-40 ...）
    val pageCount = (episodes.size + EpisodePageSize - 1) / EpisodePageSize
    var page by rememberSaveable { mutableStateOf(0) }
    val safePage = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val begin = safePage * EpisodePageSize
    val end = minOf(begin + EpisodePageSize, episodes.size)
    val pageEpisodes: List<VodInfo.VodSeries> = if (episodes.isEmpty()) {
        emptyList()
    } else {
        episodes.subList(begin.coerceIn(0, episodes.size), end.coerceIn(0, episodes.size))
    }
    val pageLabels = (0 until pageCount).map { index ->
        val start = index * EpisodePageSize + 1
        val last = minOf((index + 1) * EpisodePageSize, episodes.size)
        "$start - $last"
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val chipListState = rememberLazyListState()

    // 打开弹窗 / 切换线路 / 集数异步到达 / 切换选集：定位到当前集所在的那一页
    LaunchedEffect(show, currentFlag, playIndex, episodes.size) {
        if (show && playIndex >= 0) {
            page = (playIndex / EpisodePageSize).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }
    }
    // 翻页后：当前集在本页则滚动定位到它，否则回到本页顶部
    LaunchedEffect(safePage, show) {
        if (!show || episodes.isEmpty()) return@LaunchedEffect
        val localIndex = playIndex - safePage * EpisodePageSize
        if (localIndex in 0 until EpisodePageSize) {
            gridState.scrollToItem(localIndex)
        } else {
            gridState.scrollToItem(0)
        }
    }
    // 分组标签条自动把当前页滚动到可见区域
    LaunchedEffect(safePage, pageCount) {
        if (pageCount > 1) chipListState.animateScrollToItem(safePage)
    }

    AVBoxBottomSheet(
        onDismissRequest = { vm.dismissEpisodeSheet() },
        title = if (info.name.isNullOrEmpty()) {
                stringResource(R.string.detail_episodes)
            } else {
                stringResource(R.string.detail_episodes_of, info.name.orEmpty())
            },
        isScrollable = false,
        slideFromEnd = slideFromEnd,
        modifier = if (slideFromEnd) {
            Modifier
        } else {
            Modifier.fillMaxHeight(EpisodeSheetHeightFraction)
        },
    ) {
        val dismissAnimated = LocalSheetDismiss.current
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showQuality && qualityOptions.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(qualityOptions) { index, option ->
                        FilterChip(
                            selected = index == qualitySelected,
                            onClick = { vm.switchQuality(index) },
                            label = { Text(option) },
                            shape = RoundedCornerShape(20.dp),
                            colors = MaterialTheme.colorScheme.filterChipColors(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
            if (pageCount > 1) {
                LazyRow(
                    state = chipListState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(pageLabels) { index, label ->
                        FilterChip(
                            selected = index == safePage,
                            onClick = { page = index },
                            label = { Text(label) },
                            shape = RoundedCornerShape(20.dp),
                            colors = MaterialTheme.colorScheme.filterChipColors(),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            val maxNameLength = episodes.maxOfOrNull { it.name?.length ?: 0 } ?: 0
            val gridColumnCount = when {
                maxNameLength <= 4 -> if (slideFromEnd) 2 else 4
                maxNameLength <= 12 -> 2
                else -> 1
            }
            val gridModifier = Modifier
                .fillMaxWidth()
                .weight(1f)
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                state = gridState,
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(gridColumnCount),
                modifier = gridModifier,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 16.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                gridItemsIndexed(pageEpisodes) { localIndex, ep ->
                    val globalIndex = begin + localIndex
                    EpisodeGridChip(
                        text = ep.name ?: (globalIndex + 1).toString(),
                        selected = globalIndex == playIndex,
                        onClick = {
                            vm.onEpisodeClick(globalIndex)
                            dismissAnimated()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
