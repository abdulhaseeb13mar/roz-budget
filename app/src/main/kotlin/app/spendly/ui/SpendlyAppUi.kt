package app.spendly.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.spendly.core.designsystem.icon.SpendlyIcon
import app.spendly.core.designsystem.theme.SpendlyTheme
import app.spendly.core.model.TransactionSource
import app.spendly.core.ui.AddExpenseFab
import app.spendly.core.ui.AppMessages
import app.spendly.core.ui.OpenTrace
import app.spendly.feature.categories.CategoriesRoute
import app.spendly.feature.categories.CategoryEditRoute
import app.spendly.feature.categories.CategoryReorderRoute
import app.spendly.feature.entry.EntryRoute
import app.spendly.feature.explore.ExploreRoute
import app.spendly.feature.explore.RecentlyDeletedRoute
import app.spendly.feature.home.HomeRoute
import app.spendly.feature.insights.CategoryInsightRoute
import app.spendly.feature.insights.CompareRoute
import app.spendly.feature.insights.InsightsRoute
import app.spendly.feature.insights.YearTableRoute
import app.spendly.feature.onboarding.ImportRoute
import app.spendly.feature.onboarding.WelcomeRoute
import app.spendly.feature.settings.BackupRoute
import app.spendly.feature.settings.DeleteDataRoute
import app.spendly.feature.settings.LicencesRoute
import app.spendly.feature.settings.SettingsRoute
import app.spendly.navigation.BackupKey
import app.spendly.navigation.CategoriesKey
import app.spendly.navigation.CategoryEditKey
import app.spendly.navigation.CategoryInsightKey
import app.spendly.navigation.CategoryReorderKey
import app.spendly.navigation.CompareKey
import app.spendly.navigation.DeleteDataKey
import app.spendly.navigation.EntryKey
import app.spendly.navigation.ExploreKey
import app.spendly.navigation.HomeKey
import app.spendly.navigation.ImportKey
import app.spendly.navigation.InsightsKey
import app.spendly.navigation.LicencesKey
import app.spendly.navigation.RecentlyDeletedKey
import app.spendly.navigation.SettingsKey
import app.spendly.navigation.TabKey
import app.spendly.navigation.WelcomeKey
import app.spendly.navigation.YearTableKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private data class Tab(val key: TabKey, val label: String, val icon: String)

private val tabs = listOf(
    Tab(HomeKey, "Home", "home"),
    Tab(ExploreKey, "Explore", "query_stats"),
    Tab(InsightsKey, "Insights", "insights"),
)

/** Home is always the root; another tab sits on top of it so Back returns Home. */
private fun NavBackStack<NavKey>.selectTab(tab: TabKey) {
    if (tab == InsightsKey) OpenTrace.begin(OpenTrace.INSIGHTS)
    clear()
    add(HomeKey)
    if (tab != HomeKey) add(tab)
}

private fun NavBackStack<NavKey>.resetTo(key: NavKey) {
    clear()
    add(key)
}

@Composable
fun SpendlyAppUi(
    onboarded: Boolean,
    messages: AppMessages,
    appScope: CoroutineScope,
    modifier: Modifier = Modifier,
    startOnAdd: Boolean = false,
    showHomeRequests: Flow<Unit> = emptyFlow(),
    openBackupRequests: Flow<Unit> = emptyFlow(),
) {
    // One call site, initial keys fixed at first composition: finishing onboarding (or an import
    // that sets it) must not swap the stack under the user; afterwards the stack is restored.
    val initial = remember {
        when {
            !onboarded -> arrayOf<NavKey>(WelcomeKey)
            startOnAdd -> arrayOf(HomeKey, EntryKey())
            else -> arrayOf(HomeKey)
        }
    }
    val backStack = rememberNavBackStack(*initial)
    LaunchedEffect(backStack) {
        showHomeRequests.collect { if (backStack.firstOrNull() == HomeKey) backStack.resetTo(HomeKey) }
    }
    LaunchedEffect(backStack) {
        openBackupRequests.collect {
            // Only once set up (Home is the root); Back then leads to Settings and Home.
            if (backStack.firstOrNull() == HomeKey && backStack.lastOrNull() !is BackupKey) {
                backStack.resetTo(HomeKey)
                backStack.add(SettingsKey)
                backStack.add(BackupKey())
            }
        }
    }
    val snackbar = remember { SnackbarHostState() }
    MessagesToSnackbar(messages, snackbar, appScope)

    val top = backStack.lastOrNull()
    val onTab = top is TabKey
    val openEntry: () -> Unit = { backStack.add(EntryKey()) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = { if (onTab) AddExpenseFab(onClick = openEntry) },
        bottomBar = {
            if (onTab) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        val selected = top == tab.key
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected) backStack.selectTab(tab.key) },
                            icon = { SpendlyIcon(tab.icon, contentDescription = null, filled = selected) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = SpendlyTheme.colors.brand.copy(alpha = 0.35f)),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavDisplay(
            backStack = backStack,
            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<HomeKey> {
                    HomeRoute(
                        contentPadding = padding,
                        onOpenSettings = { backStack.add(SettingsKey) },
                        onEditExpense = { id -> backStack.add(EntryKey(editId = id)) },
                    )
                }
                entry<ExploreKey> {
                    ExploreRoute(
                        contentPadding = padding,
                        onEditExpense = { id -> backStack.add(EntryKey(editId = id)) },
                        onRecentlyDeleted = { backStack.add(RecentlyDeletedKey) },
                    )
                }
                entry<RecentlyDeletedKey> {
                    RecentlyDeletedRoute(onBack = { backStack.remove(RecentlyDeletedKey) })
                }
                entry<InsightsKey> {
                    InsightsRoute(
                        contentPadding = padding,
                        onCategory = { id -> backStack.add(CategoryInsightKey(id)) },
                        onExpense = { id -> backStack.add(EntryKey(editId = id)) },
                        onCompare = { backStack.add(CompareKey) },
                        onYears = { backStack.add(YearTableKey) },
                    )
                }
                entry<CategoryInsightKey> { key ->
                    CategoryInsightRoute(
                        id = key.id,
                        onBack = { backStack.remove(key) },
                        onCategory = { id -> backStack.add(CategoryInsightKey(id)) },
                        onExpense = { id -> backStack.add(EntryKey(editId = id)) },
                    )
                }
                entry<CompareKey> {
                    CompareRoute(onBack = { backStack.remove(CompareKey) })
                }
                entry<YearTableKey> {
                    YearTableRoute(onBack = { backStack.remove(YearTableKey) }, onMonth = { backStack.remove(YearTableKey) })
                }
                entry<EntryKey> { key ->
                    EntryRoute(
                        editId = key.editId,
                        source = runCatching { TransactionSource.valueOf(key.source) }.getOrDefault(TransactionSource.APP),
                        onClose = { backStack.remove(key) },
                    )
                }
                entry<SettingsKey> {
                    SettingsRoute(
                        onBack = { backStack.remove(SettingsKey) },
                        onBackup = { backStack.add(BackupKey()) },
                        onDeleteAll = { backStack.add(DeleteDataKey) },
                        onLicences = { backStack.add(LicencesKey) },
                        onCategories = { backStack.add(CategoriesKey) },
                        onRecentlyDeleted = { backStack.add(RecentlyDeletedKey) },
                    )
                }
                entry<CategoriesKey> {
                    CategoriesRoute(
                        onBack = { backStack.remove(CategoriesKey) },
                        onEdit = { id -> backStack.add(CategoryEditKey(id = id)) },
                        onNew = { parentId -> backStack.add(CategoryEditKey(parentId = parentId)) },
                        onReorder = { parentId -> backStack.add(CategoryReorderKey(parentId)) },
                    )
                }
                entry<CategoryEditKey> { key ->
                    CategoryEditRoute(
                        id = key.id,
                        parentId = key.parentId,
                        onClose = { backStack.remove(key) },
                        onReorder = { parentId -> backStack.add(CategoryReorderKey(parentId)) },
                    )
                }
                entry<CategoryReorderKey> { key ->
                    CategoryReorderRoute(parentId = key.parentId, onClose = { backStack.remove(key) })
                }
                entry<WelcomeKey> {
                    WelcomeRoute(
                        onImport = { backStack.add(ImportKey(fromOnboarding = true)) },
                        onDriveRestore = { backStack.add(BackupKey(fromOnboarding = true)) },
                        onStarted = { backStack.resetTo(HomeKey) },
                    )
                }
                entry<ImportKey> { key ->
                    ImportRoute(
                        onBack = { backStack.remove(key) },
                        onFinished = { backStack.resetTo(HomeKey) },
                        uri = key.uri,
                        undo = key.undo,
                    )
                }
                entry<DeleteDataKey> {
                    DeleteDataRoute(onBack = { backStack.remove(DeleteDataKey) })
                }
                entry<LicencesKey> {
                    LicencesRoute(onBack = { backStack.remove(LicencesKey) })
                }
                entry<BackupKey> { key ->
                    BackupRoute(
                        onBack = { backStack.remove(key) },
                        onImport = { uri -> backStack.add(ImportKey(fromOnboarding = key.fromOnboarding, uri = uri)) },
                        onUndoReplace = { backStack.add(ImportKey(fromOnboarding = false, undo = true)) },
                    )
                }
            },
        )
    }
}

/**
 * Shows [AppMessages] while the screen is visible. A new message replaces the current one, so
 * a burst of saves never queues stale snackbars. Actions (Undo) run in the app scope so leaving
 * the screen cannot cancel them halfway.
 */
@Composable
private fun MessagesToSnackbar(messages: AppMessages, host: SnackbarHostState, appScope: CoroutineScope) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(messages, host, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            messages.messages.collect { message ->
                host.currentSnackbarData?.dismiss()
                launch {
                    val result = host.showSnackbar(
                        message = message.text,
                        actionLabel = message.actionLabel,
                        duration = if (message.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    val action = message.onAction
                    if (result == SnackbarResult.ActionPerformed && action != null) appScope.launch { action() }
                }
            }
        }
    }
}
