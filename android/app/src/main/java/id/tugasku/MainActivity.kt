package id.tugasku

import android.content.Intent
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import id.tugasku.ui.components.FeedbackSnackbar
import id.tugasku.ui.components.FloatingNavBar
import id.tugasku.ui.components.NavItem
import androidx.compose.foundation.shape.CircleShape
import id.tugasku.ui.theme.Tokens
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import id.tugasku.data.AppSettings
import id.tugasku.ui.components.LocalMembers
import id.tugasku.ui.components.LocalSnackbar
import id.tugasku.ui.screens.NewTaskSheet
import id.tugasku.ui.screens.BrowseScreen
import id.tugasku.ui.screens.DashboardScreen
import id.tugasku.ui.screens.ProjectsTabScreen
import id.tugasku.ui.screens.InboxScreen
import id.tugasku.ui.screens.MembersScreen
import id.tugasku.ui.screens.MemberWorkScreen
import id.tugasku.ui.screens.ReviewScreen
import id.tugasku.ui.screens.LogbookScreen
import id.tugasku.ui.screens.ProjectScreen
import id.tugasku.ui.screens.ReminderHealthScreen
import id.tugasku.ui.screens.SearchScreen
import id.tugasku.ui.screens.SettingsScreen
import id.tugasku.ui.screens.SomedayScreen
import id.tugasku.ui.screens.TaskDetailScreen
import id.tugasku.ui.screens.TodayScreen
import id.tugasku.ui.screens.UpcomingScreen
import id.tugasku.ui.theme.TugaskuTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private var pendingTask by mutableStateOf<String?>(null)
    private var pendingReview by mutableStateOf(false)

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(id.tugasku.core.AppLocale.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingTask = intent?.getStringExtra(EXTRA_TASK_ID)
        pendingReview = intent?.getBooleanExtra(EXTRA_OPEN_REVIEW, false) == true
        val graph = TugaskuApp.graph(this)
        setContent {
            val settings by graph.settings.settings.collectAsStateWithLifecycle(null)
            val s = settings ?: return@setContent
            TugaskuTheme(s) {
                AppRoot(s, pendingTask, onTaskOpened = { pendingTask = null }, pendingReview, onReviewOpened = { pendingReview = false })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_TASK_ID)?.let { pendingTask = it }
        if (intent.getBooleanExtra(EXTRA_OPEN_REVIEW, false)) pendingReview = true
    }

    companion object {
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_OPEN_REVIEW = "open_review"
    }
}

private object Routes {
    const val DASHBOARD = "dashboard"
    const val PROJECTS = "projects"
    const val TODAY = "today"
    const val UPCOMING = "upcoming"
    const val INBOX = "inbox"
    const val BROWSE = "browse"
    const val PROJECT = "project/{id}"
    const val TASK = "task/{id}"
    const val SEARCH = "search"
    const val SEARCH_WITH = "search?q={q}"
    const val SOMEDAY = "someday"
    const val LOGBOOK = "logbook"
    const val SETTINGS = "settings"
    const val HEALTH = "health"
    const val WELCOME = "welcome"
    const val REVIEW = "review"
    const val MEMBERS = "members"
    const val MEMBER = "member/{id}"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

private val TABS = listOf(
    Tab(Routes.DASHBOARD, R.string.dashboard, Icons.Outlined.SpaceDashboard, Icons.Filled.SpaceDashboard),
    Tab(Routes.TODAY, R.string.tab_todo, Icons.Outlined.WbSunny, Icons.Filled.WbSunny),
    Tab(Routes.REVIEW, R.string.review, Icons.Outlined.FactCheck, Icons.Filled.FactCheck),
    Tab(Routes.PROJECTS, R.string.projects, Icons.Outlined.Folder, Icons.Filled.Folder),
    Tab(Routes.BROWSE, R.string.browse, Icons.Outlined.Menu, Icons.Filled.Menu),
)

/** Inbox and Upcoming live under Browse, but keep the bottom bar with Browse highlighted. */
private fun Tab.isSelected(route: String?) = route == this.route || (this.route == Routes.BROWSE && (route == Routes.INBOX || route == Routes.UPCOMING))

private data class QuickAddTarget(val projectId: String?, val sectionId: String?, val date: LocalDate?)

@Composable
private fun AppRoot(settings: AppSettings, pendingTask: String?, onTaskOpened: () -> Unit, pendingReview: Boolean, onReviewOpened: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val graph = TugaskuApp.graph(androidx.compose.ui.platform.LocalContext.current)
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val inboxCount by remember { graph.repository.inboxCount() }.collectAsStateWithLifecycle(0)
    var quickAdd by remember { mutableStateOf<QuickAddTarget?>(null) }
    var fabExpanded by remember { mutableStateOf(true) }
    // Lists scroll inside this scaffold, so their nested-scroll deltas reach here: down shrinks the FAB, up expands it.
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -4f) fabExpanded = false else if (available.y > 4f) fabExpanded = true
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(pendingTask) {
        pendingTask?.let {
            nav.navigate("task/$it")
            onTaskOpened()
        }
    }

    LaunchedEffect(pendingReview, settings.onboardingDone) {
        if (pendingReview && settings.onboardingDone) {
            nav.openTab(TABS.first { it.route == Routes.REVIEW })
            onReviewOpened()
        }
    }

    val openTask: (String) -> Unit = { nav.navigate("task/$it") }
    val isTab = route == Routes.INBOX || route == Routes.UPCOMING || TABS.any { it.route == route }

    val members by remember { graph.repository.members() }.collectAsStateWithLifecycle(emptyList())
    val memberMap = remember(members) { members.associateBy { it.id } }
    CompositionLocalProvider(LocalSnackbar provides snackbar, LocalMembers provides memberMap) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            val narrow = maxWidth < 380.dp
            Scaffold(
                modifier = Modifier.nestedScroll(fabScroll),
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbar) { FeedbackSnackbar(it) } },
                bottomBar = {
                    if (isTab && !wide) {
                        FloatingNavBar(
                            items = TABS.map { tab ->
                                NavItem(stringResource(tab.label), tab.icon, tab.selectedIcon, if (tab.route == Routes.BROWSE) inboxCount else 0)
                            },
                            selected = TABS.indexOfFirst { it.isSelected(route) },
                            onSelect = { nav.openTab(TABS[it]) },
                        )
                    }
                },
                floatingActionButton = {
                    if (route == Routes.TODAY) {
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "fab")
                        val newTaskLabel = stringResource(R.string.new_task)
                        ExtendedFloatingActionButton(
                            text = { Text(stringResource(R.string.new_task), style = MaterialTheme.typography.labelLarge) },
                            icon = { Icon(Icons.Filled.Add, null, Modifier.size(Tokens.iconLabel)) },
                            expanded = fabExpanded && !narrow,
                            interactionSource = interaction,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            // Without the bottom bar nothing lifts the FAB above the system navigation bar.
                            // The text label animates away when collapsed, so the name must not depend on it.
                            modifier = Modifier.then(if (wide) Modifier.navigationBarsPadding() else Modifier)
                                .semantics { contentDescription = newTaskLabel }
                                .graphicsLayer { scaleX = scale; scaleY = scale },
                            onClick = {
                                quickAdd = QuickAddTarget(null, null, if (route == Routes.TODAY) LocalDate.now() else null)
                            },
                        )
                    }
                },
            ) { padding ->
                Row(Modifier.fillMaxSize()) {
                    if (isTab && wide) {
                        NavigationRail(Modifier.padding(padding)) {
                            TABS.forEach { tab ->
                                NavigationRailItem(
                                    selected = tab.isSelected(route),
                                    onClick = { nav.openTab(tab) },
                                    icon = { TabIcon(tab, inboxCount, tab.isSelected(route)) },
                                    label = { Text(stringResource(tab.label)) },
                                )
                            }
                        }
                    }
                    // On tablets the screens stay a readable column instead of stretching labels and values apart.
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH)) {
                            AppNavHost(
                                nav, settings, padding, openTask,
                                onQuickAdd = { pid, sid -> quickAdd = QuickAddTarget(pid, sid, null) },
                                onNewTask = { quickAdd = QuickAddTarget(null, null, null) },
                            )
                        }
                    }
                }
            }
        }
    }

    quickAdd?.let { target ->
        NewTaskSheet(target.projectId, target.date, onDismiss = { quickAdd = null })
    }
}

private fun NavHostController.openTab(tab: Tab) = navigate(tab.route) {
    popUpTo(Routes.DASHBOARD) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun TabIcon(tab: Tab, inboxCount: Int, selected: Boolean) {
    val icon = if (selected) tab.selectedIcon else tab.icon
    if (tab.route == Routes.BROWSE && inboxCount > 0) {
        BadgedBox(badge = { Badge { Text("$inboxCount") } }) { Icon(icon, null) }
    } else {
        Icon(icon, null)
    }
}

@Composable
private fun AppNavHost(
    nav: NavHostController,
    settings: AppSettings,
    padding: PaddingValues,
    openTask: (String) -> Unit,
    onQuickAdd: (String, String?) -> Unit,
    onNewTask: () -> Unit,
) {
    val back: () -> Unit = { nav.popBackStack() }
    val search: () -> Unit = { nav.navigate(Routes.SEARCH) }
    NavHost(nav, startDestination = if (settings.onboardingDone) Routes.DASHBOARD else Routes.WELCOME) {
        composable(Routes.WELCOME) {
            ReminderHealthScreen(onBack = {
                nav.navigate(Routes.DASHBOARD) { popUpTo(Routes.WELCOME) { inclusive = true } }
            }, onboarding = true)
        }
        composable(Routes.DASHBOARD) {
            DashboardScreen(
                openTask, onOpenProject = { nav.navigate("project/$it") }, onSearch = search, padding = padding,
                onOpenReview = { nav.openTab(TABS.first { it.route == Routes.REVIEW }) },
                onAllProjects = { nav.openTab(TABS.first { it.route == Routes.PROJECTS }) },
                onSearchText = { nav.navigate("search?q=" + android.net.Uri.encode(it)) },
                onOpenMember = { nav.navigate("member/$it") },
            )
        }
        composable(Routes.PROJECTS) {
            ProjectsTabScreen(
                onProject = { nav.navigate("project/$it") }, onSearch = search, padding = padding,
                onOpenMember = { nav.navigate("member/$it") }, onManageTeam = { nav.navigate(Routes.MEMBERS) },
            )
        }
        composable(Routes.TODAY) { TodayScreen(openTask, search, padding) }
        composable(Routes.UPCOMING) { UpcomingScreen(openTask, search, padding) }
        composable(Routes.INBOX) { InboxScreen(openTask, search, padding) }
        composable(Routes.BROWSE) {
            BrowseScreen(
                onProject = { nav.navigate("project/$it") },
                onSomeday = { nav.navigate(Routes.SOMEDAY) },
                onLogbook = { nav.navigate(Routes.LOGBOOK) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onSearch = search,
                onInbox = { nav.navigate(Routes.INBOX) },
                onUpcoming = { nav.navigate(Routes.UPCOMING) },
                onMembers = { nav.navigate(Routes.MEMBERS) },
                padding = padding,
            )
        }
        composable(Routes.PROJECT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            ProjectScreen(entry.arguments!!.getString("id")!!, openTask, back, onQuickAdd)
        }
        composable(Routes.TASK, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            TaskDetailScreen(entry.arguments!!.getString("id")!!, back, openTask)
        }
        composable(Routes.SEARCH_WITH, arguments = listOf(navArgument("q") { type = NavType.StringType; defaultValue = "" })) { entry ->
            SearchScreen(openTask, back, entry.arguments?.getString("q").orEmpty())
        }
        composable(Routes.SOMEDAY) { SomedayScreen(openTask, back) }
        composable(Routes.LOGBOOK) { LogbookScreen(openTask, back) }
        composable(Routes.SETTINGS) { SettingsScreen(back) { nav.navigate(Routes.HEALTH) } }
        composable(Routes.HEALTH) { ReminderHealthScreen(back) }
        composable(Routes.REVIEW) {
            ReviewScreen(null, onOpenProject = { nav.navigate("project/$it") }, onOpenTask = openTask, onMembers = { nav.navigate(Routes.MEMBERS) }, onBack = null, padding = padding)
        }
        composable(Routes.MEMBERS) { MembersScreen(back) { nav.navigate("member/$it") } }
        composable(Routes.MEMBER, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            MemberWorkScreen(entry.arguments!!.getString("id")!!, back, openTask) { nav.navigate("project/$it") }
        }
    }
}

private val MAX_CONTENT_WIDTH = 640.dp
