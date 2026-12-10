package apf.mobile.presentation.app

import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.navigation.*
import apf.mobile.presentation.features.catalog.*
import apf.mobile.presentation.features.home.HomeScreen
import apf.mobile.presentation.features.settings.AppearanceScreen
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.BrowseParks
import androidx.compose.ui.platform.testTag
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.application.ensureAnonymousIdentity
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalFocusManager
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ApfShell(
    environment: Environment, version: String, preferences: LocalPreferences,
    browse: BrowseParks, onAppearanceChanged: (Boolean) -> Unit = {},
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    diagnostics: LocalDiagnostics? = null,
    packRecipeProbe: PackRecipeProbe? = null,
) {
    var appearance by remember(preferences) { mutableStateOf(Appearance.fromStored(preferences.readAppearance())) }
    var onboarding by remember(preferences) { mutableStateOf(!preferences.onboardingDismissed()) }
    LaunchedEffect(preferences) { ensureAnonymousIdentity(preferences) }
    var navigation by remember(preferences) { mutableStateOf(NavigationSnapshot.decode(preferences.readNavigation())) }
    val destination = Destination.fromStored(navigation.route)
    val listState = rememberLazyListState(navigation.listIndex, navigation.listOffset)
    val detailState = rememberLazyListState(navigation.detailIndex, navigation.detailOffset)
    val session = remember(browse) { CatalogStateHolder(browse) }

    fun save(next: NavigationSnapshot) {
        val normalized = next.normalized()
        if (navigation == normalized) return
        navigation = normalized
        preferences.writeNavigation(NavigationSnapshot.encode(normalized))
    }
    fun navigate(next: Destination) { save(navigation.navigate(next)) }
    fun goBack() { save(navigation.back()) }
    fun load(text: String, page: Int) {
        session.resetSearch()
        listState.requestScrollToItem(0)
        save(navigation.copy(submitted = text.trim(), page = page, parkId = "", listIndex = 0, listOffset = 0, detailIndex = 0, detailOffset = 0))
        session.requestReload()
    }
    fun open(id: String) {
        session.resetDetail()
        detailState.requestScrollToItem(0)
        save(navigation.copy(parkId = id, detailIndex = 0, detailOffset = 0))
        session.requestReload()
    }

    // Only the visible explorer owns the request. Leaving cancels it; returning resumes
    // an unfinished request, or uses the completed bounded page already held in memory.
    val submitted = navigation.submitted
    val page = navigation.page
    val parkId = navigation.parkId
    LaunchedEffect(browse, destination, submitted, page, parkId, session.retry) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        if (parkId.isNotBlank()) {
            session.loadDetail(parkId) {
                detailState.requestScrollToItem(navigation.detailIndex, navigation.detailOffset)
            }
        } else if (page > 0) {
            session.loadList(submitted, page) {
                listState.requestScrollToItem(navigation.listIndex, navigation.listOffset)
            }
        }
    }

    // Persist scroll only when idle and after a real page/detail is available. Do not
    // overwrite a restored position with the temporary loading-only layout.
    LaunchedEffect(destination, parkId, session.result, session.detail) {
        if (destination != Destination.EXPLORE) return@LaunchedEffect
        val detailVisible = parkId.isNotBlank()
        if (detailVisible && session.detail !is CatalogResult.Data) return@LaunchedEffect
        if (!detailVisible && session.result !is CatalogResult.Data) return@LaunchedEffect
        val state = if (detailVisible) detailState else listState
        snapshotFlow {
            if (state.isScrollInProgress || state.layoutInfo.totalItemsCount == 0) null
            else state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        }.collect { position ->
            if (position != null) {
                val next = if (detailVisible) navigation.copy(detailIndex = position.first, detailOffset = position.second)
                    else navigation.copy(listIndex = position.first, listOffset = position.second)
                if (next != navigation) save(next)
            }
        }
    }

    systemBack(destination != Destination.HOME, ::goBack)
    val dark = appearance.isDark(isSystemInDarkTheme())
    SideEffect { onAppearanceChanged(dark) }
    ApfTheme(dark = dark) {
        ApfScaffold {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (destination) {
                        Destination.HOME -> HomeScreen(environment, version, onboarding, {
                            preferences.dismissOnboarding()
                            onboarding = false
                        }) { navigate(Destination.EXPLORE) }
                        Destination.EXPLORE -> CatalogRoute(environment, version,
                            session.exploreState(navigation.query, navigation.submitted, navigation.page),
                            session.detailState(navigation.parkId), listState, detailState,
                            { save(navigation.copy(query = it.take(80))) }, ::load, ::open, ::goBack,
                            { session.refresh(navigation.parkId.isNotBlank()) })
                        Destination.ME -> AppearanceScreen(appearance, if (environment == Environment.DEV) diagnostics else null, version, if (environment == Environment.DEV) packRecipeProbe else null) { next ->
                            preferences.writeAppearance(next.name)
                            appearance = next
                        }
                        else -> Unit
                    }
                }
                ApfNavigation(destination, ::navigate)
            }
        }
    }
}
