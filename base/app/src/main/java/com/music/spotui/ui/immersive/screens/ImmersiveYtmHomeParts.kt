package com.music.spotui.ui.immersive.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.music.spotui.data.entity.HomeFacet
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.HomeSection
import com.music.spotui.ui.components.pressHint
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.components.immersiveClickable

/** Server categories on the same Immersive chip strip as Spotify. */
@Composable
internal fun ImmersiveYtmFacets(facets: List<HomeFacet>, selected: String, select: (String) -> Unit) {
    ImmersiveChipRow {
        ImmersiveChip(stringResource(R.string.filter_chip_all_label), selected = selected.isEmpty()) { select("") }
        facets.forEach { chip ->
            ImmersiveChip(chip.label, selected = chip.id == selected) { select(chip.id) }
        }
    }
}

/** All YTM shortcuts in the existing two-column compact Immersive tiles, with paging. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ImmersiveYtmShortcuts(
    navController: NavController,
    section: HomeSection,
    playingContext: State<String>,
    onMenu: (HomeItem) -> Unit,
    onSeeAll: (() -> Unit)?,
) {
    val columns = com.music.spotui.ui.components.windowSize().columns(2, 280.dp)
    val pages = remember(section.items, columns) { section.items.chunked(columns * 3) }
    if (pages.isEmpty()) return
    val pager = rememberPagerState(pageCount = { pages.size })
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Immersive.Gutter).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(section.title, style = Immersive.Subhead, modifier = Modifier.weight(1f))
            if (onSeeAll != null) Text(stringResource(R.string.immersive_shell_see_all), style = Immersive.Subhead.copy(color = Immersive.Accent),
                modifier = Modifier.padding(start = 12.dp).immersiveClickable(onClick = onSeeAll))
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(210.dp), verticalAlignment = Alignment.Top) { page ->
            ShortcutGrid(navController, pages[page], playingContext, pinned = section.pinnedUris, onMenu = onMenu)
        }
        if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            repeat(pages.size) { page ->
                Box(Modifier.size(5.dp).clip(CircleShape).background(Immersive.Text.copy(alpha = if (pager.currentPage == page) 0.8f else 0.25f)))
            }
        }
    }
}


/** Recommendations use compact Immersive rows; every server item remains reachable by swiping. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ImmersiveYtmListSection(
    navController: NavController,
    section: HomeSection,
    playingContext: State<String>,
    onMenu: (HomeItem) -> Unit,
    onSeeAll: (() -> Unit)?,
) {
    val pages = remember(section.items) { section.items.chunked(4) }
    if (pages.isEmpty()) return
    val pager = rememberPagerState(pageCount = { pages.size })
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
        com.music.spotui.ui.immersive.components.SectionHeader(section.title, onSeeAll, subtitle = section.subtitle)
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height((pages.first().size * 68).dp),
            verticalAlignment = Alignment.Top) { page ->
            Column {
                pages[page].forEach { item ->
                    com.music.spotui.ui.immersive.components.ImmersiveListRow(
                        title = item.name,
                        subtitle = item.cardSubtitle(),
                        imageUrl = item.imageUrl,
                        round = item is HomeItem.Artist,
                        onClick = { com.music.spotui.ui.components.onHomeItemClick(navController, item) },
                        onMore = { onMenu(item) },
                        modifier = Modifier.height(68.dp).pressHint { com.music.spotui.ui.components.prefetchHomeItem(item) },
                        playing = item.isPlayingIn(playingContext.value),
                    )
                }
            }
        }
        if (pages.size > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            repeat(pages.size) { page ->
                Box(Modifier.size(5.dp).clip(CircleShape).background(Immersive.Text.copy(alpha = if (pager.currentPage == page) 0.8f else 0.25f)))
            }
        }
    }
}
