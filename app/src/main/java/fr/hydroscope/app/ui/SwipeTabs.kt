package fr.hydroscope.app.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Onglets que l'on change en touchant leur titre ou en glissant le doigt sur la page.
 * Sur un graphique, le glissement reste réservé à la lecture des valeurs (le graphique le consomme).
 */
@Composable
fun ColumnScope.SwipeTabs(
    titles: List<String>,
    selected: Int,
    onSelected: (Int) -> Unit,
    background: Color,
    between: @Composable () -> Unit = {},
    page: @Composable (Int) -> Unit,
) {
    val pager = rememberPagerState(initialPage = selected.coerceIn(0, (titles.size - 1).coerceAtLeast(0))) { titles.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { onSelected(it) } }
    LaunchedEffect(selected, titles.size) {
        if (selected in titles.indices && selected != pager.settledPage) pager.animateScrollToPage(selected)
    }
    PrimaryScrollableTabRow(selectedTabIndex = pager.currentPage.coerceIn(0, (titles.size - 1).coerceAtLeast(0)), containerColor = background, edgePadding = 12.dp) {
        titles.forEachIndexed { i, t ->
            Tab(
                selected = pager.currentPage == i,
                onClick = { scope.launch { pager.animateScrollToPage(i) } },
                text = { Text(t, style = MaterialTheme.typography.titleSmall) },
            )
        }
    }
    between()
    HorizontalPager(pager, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top) { i -> page(i) }
}
