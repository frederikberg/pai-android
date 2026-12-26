package com.frederikberg.pai.quickactions

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.api.getTodosMe
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.quickactions.Placement
import com.frederikberg.pai.kit.quickactions.QuickAction
import com.frederikberg.pai.kit.quickactions.QuickItem
import com.frederikberg.pai.kit.quickactions.ULTRAFAST_TYPE
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.settings.pushDevicesStore
import com.frederikberg.pai.start.appStatus
import kotlinx.coroutines.launch

/** The Quick Actions app: tiles that do one thing each. [camera] takes a picture for a new session at once. */
@Composable
fun QuickActionsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    camera: Boolean = false,
) {
    val context = LocalContext.current
    val store = remember(graph, connection) { graph.quickActionsStore(connection) }
    val offer = remember(graph, connection) { graph.sessionOffer(connection) }
    val arrangement by store.arrangement.collectAsState()
    val offered by offer.types.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    LaunchedEffect(offer) { offer.refresh() }

    val usable = { item: QuickItem ->
        when (item) {
            is QuickItem.Action -> item.action.isAvailable(capabilities, offered)
            is QuickItem.Page -> capabilities.canOpenTodos
            is QuickItem.Link -> true
        }
    }

    var editing by rememberSaveable { mutableStateOf(false) }
    // The id of the link being edited, "" for a new one.
    var linkOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingPage by rememberSaveable { mutableStateOf(false) }
    var pausing by rememberSaveable { mutableStateOf(false) }
    BackHandler(editing) { editing = false }

    // Kept across the activity being recreated while the camera app is in front.
    var photo by rememberSaveable { mutableStateOf<Uri?>(null) }
    val takePicture =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            photo?.takeIf { taken }?.let {
                nav.open(Route.NewSession(type = ULTRAFAST_TYPE, attachUris = listOf(it.toString())))
            }
        }
    val noCamera = stringResource(R.string.quickactions_camera_failed)

    fun openCamera() {
        val target = PickedFiles.cameraTarget(context)
        photo = target
        try {
            takePicture.launch(target)
        } catch (e: ActivityNotFoundException) {
            graph.notices.show(noCamera)
        }
    }
    var cameraAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(camera) {
        if (camera && !cameraAsked) {
            cameraAsked = true
            openCamera()
        }
    }

    val noLink = stringResource(R.string.quickactions_link_failed)

    fun tap(item: QuickItem) {
        when (item) {
            is QuickItem.Action ->
                when (item.action) {
                    QuickAction.Camera -> openCamera()
                    QuickAction.PausePush -> pausing = true
                    else ->
                        item.action.link
                            ?.let(DeepLink::parse)
                            ?.let(nav::openLink)
                }
            is QuickItem.Page -> DeepLink.parse("pai://todos/${item.page.key}")?.let(nav::openLink)
            is QuickItem.Link ->
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.link.url)))
                } catch (e: ActivityNotFoundException) {
                    graph.notices.show(noLink)
                }
        }
    }

    if (editing) {
        QuickActionsEditScreen(
            arrangement = arrangement,
            usable = usable,
            onMove = { from, over -> store.change { it.moved(from, over) } },
            onEditLink = { linkOpen = it.link.id },
            onRemovePage = { item -> store.change { it.withoutPage(item.page.key) } },
            onAddLink = { linkOpen = "" },
            onAddPage = if (capabilities.canOpenTodos) ({ choosingPage = true }) else null,
            onDone = { editing = false },
        )
    } else {
        val noShortcuts = stringResource(R.string.quickactions_no_shortcuts)
        val tiles = QuickSettingsTile.offered(QuickAction.UltraFast.isAvailable(capabilities, offered))
        val tileNames = tiles.map { stringResource(it.label) }.joinToString()
        var tilesAdded by remember(tiles) { mutableStateOf(AddedTiles.all(context, tiles)) }
        LifecycleResumeEffect(tiles) {
            tilesAdded = AddedTiles.all(context, tiles)
            onPauseOrDispose {}
        }
        val allThere = stringResource(R.string.quickactions_qs_all_there)
        val tileFailed = stringResource(R.string.quickactions_qs_failed)
        val grid = arrangement.items(Placement.Grid).filter(usable)
        val more = arrangement.items(Placement.More).filter(usable)
        val lines = (grid + more).mapNotNull { it.appWithLine }.associateWith { graph.appStatus(connection, it) }
        LaunchedEffect(lines.keys) { lines.values.forEach { launch { it.refresh() } } }
        QuickActionsScreen(
            grid = grid,
            more = more,
            lines =
                lines
                    .mapNotNull { (app, status) ->
                        status.line
                            .collectAsState()
                            .value
                            ?.let { app to it }
                    }.toMap(),
            tileNames = tileNames,
            tilesAdded = tilesAdded,
            callbacks =
                QuickActionsCallbacks(
                    onTap = ::tap,
                    onMove = { item, to -> store.change { it.placed(item.key, to) } },
                    onPin = { item, look ->
                        if (!PinShortcuts.pin(context, item, look)) graph.notices.show(noShortcuts)
                    },
                    onEdit = { editing = true },
                    onAddTiles =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            {
                                addTiles(context, tiles) { result ->
                                    when (result) {
                                        TileAddResult.AllThere -> {
                                            tilesAdded = true
                                            graph.notices.show(allThere)
                                        }
                                        TileAddResult.Failed -> graph.notices.show(tileFailed)
                                        TileAddResult.Declined -> Unit
                                    }
                                }
                            }
                        } else {
                            null
                        },
                    onBack = nav::back,
                ),
        )
    }

    linkOpen?.let { id ->
        LinkSheet(
            link = arrangement.links.firstOrNull { it.id == id },
            onSave = { link -> store.change { it.withLink(link) } },
            onDelete = { link -> store.change { it.withoutLink(link.id) } },
            onDismiss = { linkOpen = null },
        )
    }
    if (choosingPage) {
        var me by remember { mutableStateOf<TodosMe?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            try {
                me = connection.api.getTodosMe()
            } catch (e: ApiError) {
                failed = true
            }
        }
        PageSheet(
            me = me,
            failed = failed,
            onPick = { page -> store.change { it.withPage(page) } },
            onDismiss = { choosingPage = false },
        )
    }
    if (pausing) {
        val devices = remember(graph, connection) { graph.pushDevicesStore(connection) }
        val state by devices.state.collectAsState()
        LaunchedEffect(devices) { devices.load() }
        val phone = state.devices?.firstOrNull { it.thisDevice }
        val noPush = stringResource(R.string.quickactions_pause_no_push)
        LaunchedEffect(state.devices != null, state.error) {
            val nothing = state.devices != null && phone == null
            if (nothing || (state.devices == null && state.error != null)) {
                graph.notices.show(state.error ?: noPush)
                pausing = false
            }
        }
        if (phone != null) {
            PauseSheet(
                pausedUntil = devices.pausedUntil(phone),
                onPause = { preset -> graph.appScope.launch { devices.pause(phone, preset) } },
                onResume = { graph.appScope.launch { devices.resume(phone) } },
                onDismiss = { pausing = false },
            )
        }
    }
}
