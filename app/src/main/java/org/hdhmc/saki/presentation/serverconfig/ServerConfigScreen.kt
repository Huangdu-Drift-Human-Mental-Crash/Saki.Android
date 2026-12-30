package org.hdhmc.saki.presentation.serverconfig

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.presentation.ConfirmationDialog
import org.hdhmc.saki.presentation.asString
import org.hdhmc.saki.presentation.displayLabel
import org.hdhmc.saki.presentation.obscuredByOverlay
import org.hdhmc.saki.presentation.rememberPredictiveBackMotion
import org.hdhmc.saki.presentation.rememberBrowseBackgroundBrush
import org.hdhmc.saki.ui.theme.SakiChromeIconButton
import org.hdhmc.saki.ui.theme.sakiCardContainerColor
import org.hdhmc.saki.ui.theme.sakiSelectedContainerColor
import org.hdhmc.saki.ui.theme.sakiTonalContainerColor
import org.hdhmc.saki.ui.theme.SakiAndroidTheme
import kotlinx.coroutines.flow.collectLatest

@Composable
fun ServerConfigRoute(
    activeServerId: Long?,
    onSelectServer: (Long) -> Unit,
    onCloseManager: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ServerConfigViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var deletingServerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var managerOpened by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        if (!managerOpened) {
            viewModel.openManager()
            managerOpened = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.setupCompleted.collect { onCloseManager() }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { message ->
            snackbarHostState.showSnackbar(
                message = message.asString(context),
                duration = SnackbarDuration.Short,
            )
        }
    }

    fun dismissEditor() {
        confirmDiscard = false
        viewModel.dismissEditor()
        if (uiState.servers.isEmpty()) onCloseManager()
    }

    fun requestDismiss() {
        if (uiState.isSaving) return
        if (uiState.isDirty) confirmDiscard = true else dismissEditor()
    }

    BackHandler(enabled = uiState.editor != null, onBack = ::requestDismiss)
    if (confirmDiscard && uiState.editor != null) {
        ConfirmationDialog(
            actionLabel = R.string.server_config_discard,
            message = stringResource(R.string.server_config_discard_body),
            onConfirm = ::dismissEditor,
            onDismiss = { confirmDiscard = false },
        )
    }
    uiState.servers.firstOrNull { it.id == deletingServerId }?.let { server ->
        ConfirmationDialog(
            actionLabel = R.string.server_config_delete,
            message = stringResource(R.string.server_config_delete_body, server.name),
            onConfirm = {
                deletingServerId = null
                viewModel.deleteServer(server.id)
            },
            onDismiss = { deletingServerId = null },
        )
    }

    val managerBackMotion = rememberPredictiveBackMotion(
        enabled = uiState.editor == null,
        onBack = onCloseManager,
    )

    ServerConfigScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onClose = { if (uiState.editor == null) managerBackMotion.dismiss() },
        modifier = modifier.then(managerBackMotion.modifier),
        activeServerId = activeServerId,
        onSelectServer = onSelectServer,
        onAddServer = viewModel::startAddingServer,
        onEditServer = viewModel::editServer,
        onDeleteServer = { deletingServerId = it },
        onDismissEditor = ::requestDismiss,
        onNameChanged = viewModel::updateServerName,
        onUsernameChanged = viewModel::updateUsername,
        onPasswordChanged = viewModel::updatePassword,
        onClientNameChanged = viewModel::updateClientName,
        onApiVersionChanged = viewModel::updateApiVersion,
        onAddEndpoint = viewModel::addEndpoint,
        onRemoveEndpoint = viewModel::removeEndpoint,
        onMoveEndpoint = viewModel::moveEndpoint,
        onEndpointLabelChanged = viewModel::updateEndpointLabel,
        onEndpointUrlChanged = viewModel::updateEndpointUrl,
        onTestEndpoint = viewModel::testEndpoint,
        onSaveServer = viewModel::saveServer,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerConfigScreen(
    uiState: ServerConfigUiState,
    snackbarHostState: SnackbarHostState,
    activeServerId: Long?,
    onSelectServer: (Long) -> Unit,
    onClose: (() -> Unit)? = null,
    onAddServer: () -> Unit,
    onEditServer: (Long) -> Unit,
    onDeleteServer: (Long) -> Unit,
    onDismissEditor: () -> Unit,
    onNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onClientNameChanged: (String) -> Unit,
    onApiVersionChanged: (String) -> Unit,
    onAddEndpoint: () -> Unit,
    onRemoveEndpoint: (Long) -> Unit,
    onMoveEndpoint: (Long, Int) -> Unit,
    onEndpointLabelChanged: (Long, String) -> Unit,
    onEndpointUrlChanged: (Long, String) -> Unit,
    onTestEndpoint: (Long) -> Unit,
    onSaveServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val editing = uiState.editor != null
    Box(modifier = modifier.fillMaxSize().background(rememberBrowseBackgroundBrush())) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .obscuredByOverlay(editing)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.server_config_title),
                            modifier = Modifier.semantics { heading() },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (onClose != null) {
                            SakiChromeIconButton(
                                onClick = onClose,
                                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.library_back),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
            snackbarHost = { if (!editing) SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (uiState.servers.isNotEmpty() && !editing) {
                    ExtendedFloatingActionButton(
                        onClick = onAddServer,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Text(
                            text = stringResource(R.string.server_config_add_server),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    if (uiState.serversLoaded) {
                        ServerProfileSummary(serverCount = uiState.servers.size)
                    } else {
                        CircularProgressIndicator()
                    }
                }

                if (uiState.serversLoaded && uiState.servers.isEmpty() && uiState.editor == null) {
                    item {
                        EmptyStateCard(onAddServer = onAddServer)
                    }
                } else {
                    items(
                        items = uiState.servers,
                        key = ServerConfig::id,
                    ) { server ->
                        ServerCard(
                            server = server,
                            active = server.id == activeServerId,
                            onSelectServer = { onSelectServer(server.id) },
                            onEditServer = { onEditServer(server.id) },
                            onDeleteServer = { onDeleteServer(server.id) },
                        )
                    }
                }
            }
        }

        Box(Modifier.matchParentSize()) {
            // Keep the last editor while it animates out: AnimatedVisibility plays its exit only
            // if there is still content to draw, but uiState.editor is already null by then.
            var lastEditor by remember { mutableStateOf<ServerEditorState?>(null) }
            LaunchedEffect(uiState.editor) { uiState.editor?.let { lastEditor = it } }

            AnimatedVisibility(
                visible = editing,
                enter = fadeIn(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessLow,
                    ),
                ) + slideInVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow,
                    ),
                    initialOffsetY = { fullHeight -> fullHeight / 3 },
                ),
                exit = fadeOut(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) + slideOutVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    targetOffsetY = { fullHeight -> fullHeight / 2 },
                ),
            ) {
                val editor = uiState.editor ?: lastEditor ?: return@AnimatedVisibility
                key(editor.editorSessionId) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.48f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onDismissEditor,
                                ),
                        )

                        ServerEditorSheet(
                            editor = editor,
                            isSaving = uiState.isSaving,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                            onDismissEditor = onDismissEditor,
                            onNameChanged = onNameChanged,
                            onUsernameChanged = onUsernameChanged,
                            onPasswordChanged = onPasswordChanged,
                            onClientNameChanged = onClientNameChanged,
                            onApiVersionChanged = onApiVersionChanged,
                            onAddEndpoint = onAddEndpoint,
                            onRemoveEndpoint = onRemoveEndpoint,
                            onMoveEndpoint = onMoveEndpoint,
                            onEndpointLabelChanged = onEndpointLabelChanged,
                            onEndpointUrlChanged = onEndpointUrlChanged,
                            onTestEndpoint = onTestEndpoint,
                            onSaveServer = onSaveServer,
                        )
                    }
                }
            }
            if (editing) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding(),
                )
            }
        }
    }
}

@Composable
private fun serverCardContainerColor(): Color = sakiCardContainerColor()

@Composable
private fun serverTonalContainerColor(): Color = sakiTonalContainerColor()

@Composable
private fun serverBadgeContainerColor(): Color = sakiTonalContainerColor()

@Composable
private fun ServerProfileSummary(serverCount: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.server_config_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (serverCount == 0) {
                stringResource(R.string.server_config_no_saved_servers)
            } else {
                pluralStringResource(R.plurals.server_config_server_profile_count_ready, serverCount, serverCount)
            },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun EmptyStateCard(
    onAddServer: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = serverCardContainerColor(),
        ),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.server_config_start_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(R.string.server_config_start_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onAddServer) {
                Text(stringResource(R.string.server_config_create_server))
            }
        }
    }
}

@Composable
private fun ServerCard(
    server: ServerConfig,
    active: Boolean,
    onSelectServer: () -> Unit,
    onEditServer: () -> Unit,
    onDeleteServer: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (active) sakiSelectedContainerColor() else serverCardContainerColor(),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (active) {
                        Text(
                            text = stringResource(R.string.player_endpoint_active),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = server.name,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "${server.username}  •  ${server.clientName}  •  ${
                            stringResource(R.string.server_config_api_version, server.apiVersion)
                        }",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.server_config_endpoint_count,
                            server.endpoints.size,
                            server.endpoints.size,
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                server.endpoints.forEach { endpoint ->
                    EndpointBadge(endpoint = endpoint)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!active) {
                        Button(onClick = onSelectServer) {
                            Text(stringResource(R.string.browse_switch_server))
                        }
                    }
                    TextButton(onClick = onEditServer) {
                        Text(stringResource(R.string.server_config_manage))
                    }
                }
                TextButton(
                    onClick = onDeleteServer,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.server_config_delete))
                }
            }
        }
    }
}

@Composable
private fun EndpointBadge(
    endpoint: ServerEndpoint,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = serverBadgeContainerColor(),
    ) {
        Text(
            text = buildString {
                append(endpoint.displayLabel().asString())
                append(" • ")
                append(endpoint.baseUrl)
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ServerEditorSheet(
    editor: ServerEditorState,
    isSaving: Boolean,
    onDismissEditor: () -> Unit,
    onNameChanged: (String) -> Unit,
    onUsernameChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onClientNameChanged: (String) -> Unit,
    onApiVersionChanged: (String) -> Unit,
    onAddEndpoint: () -> Unit,
    onRemoveEndpoint: (Long) -> Unit,
    onMoveEndpoint: (Long, Int) -> Unit,
    onEndpointLabelChanged: (Long, String) -> Unit,
    onEndpointUrlChanged: (Long, String) -> Unit,
    onTestEndpoint: (Long) -> Unit,
    onSaveServer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
    ) {
        BoxWithConstraints(modifier = Modifier.safeDrawingPadding()) {
            val compactEditor = maxWidth < 560.dp
            val focusManager = LocalFocusManager.current
            var advanced by rememberSaveable { mutableStateOf(false) }
            var showPassword by remember { mutableStateOf(false) }
            val errorRequester = remember { BringIntoViewRequester() }
            var consumedAttempt by rememberSaveable { mutableIntStateOf(0) }
            LaunchedEffect(editor.validationAttempt) {
                if (editor.validationAttempt <= consumedAttempt) return@LaunchedEffect
                withFrameNanos { }
                consumedAttempt = editor.validationAttempt
                errorRequester.bringIntoView()
            }
            fun errorTarget(field: ServerField): Modifier = if (editor.errors.keys.firstOrNull() == field) {
                Modifier.bringIntoViewRequester(errorRequester)
            } else {
                Modifier
            }
            val usernameFocus = remember { FocusRequester() }
            val passwordFocus = remember { FocusRequester() }
            val clientFocus = remember { FocusRequester() }
            val versionFocus = remember { FocusRequester() }
            val labelFocus = remember(editor.endpoints.size) { List(editor.endpoints.size) { FocusRequester() } }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (editor.serverId == 0L) {
                                stringResource(R.string.server_config_new_server)
                            } else {
                                stringResource(R.string.server_config_edit_server)
                            },
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = stringResource(R.string.server_config_editor_body),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SakiChromeIconButton(
                        onClick = onDismissEditor,
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.server_config_close),
                    )
                }

                editor.errors[ServerField.Form]?.let { error ->
                    Surface(
                        modifier = errorTarget(ServerField.Form),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = error.asString(),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }

                editor.EditorTextField(
                    field = ServerField.Name,
                    value = editor.name,
                    onValueChange = onNameChanged,
                    label = R.string.server_config_profile_name,
                    modifier = errorTarget(ServerField.Name),
                    placeholder = R.string.server_config_profile_name_placeholder,
                    next = usernameFocus,
                    enabled = !isSaving,
                )

                ResponsiveFieldPair(
                    compact = compactEditor,
                    first = {
                        editor.EditorTextField(
                            field = ServerField.Username,
                            value = editor.username,
                            onValueChange = onUsernameChanged,
                            label = R.string.server_config_username,
                            modifier = errorTarget(ServerField.Username).focusRequester(usernameFocus),
                            next = passwordFocus,
                            enabled = !isSaving,
                        )
                    },
                    second = {
                        editor.EditorTextField(
                            field = ServerField.Password,
                            value = editor.password,
                            onValueChange = onPasswordChanged,
                            label = R.string.server_config_password,
                            modifier = errorTarget(ServerField.Password).focusRequester(passwordFocus),
                            next = if (advanced) clientFocus else labelFocus.firstOrNull(),
                            enabled = !isSaving,
                            keyboardType = KeyboardType.Password,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(
                                            if (showPassword) R.string.server_config_hide_password else R.string.server_config_show_password,
                                        ),
                                    )
                                }
                            },
                        )
                    },
                )

                TextButton(onClick = { advanced = !advanced }) {
                    Text(stringResource(R.string.server_config_advanced))
                    Icon(if (advanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                if (advanced) {
                    ResponsiveFieldPair(
                        compact = compactEditor,
                        first = {
                            editor.EditorTextField(
                                value = editor.clientName,
                                onValueChange = onClientNameChanged,
                                label = R.string.server_config_client_name,
                                modifier = Modifier.focusRequester(clientFocus),
                                next = versionFocus,
                                enabled = !isSaving,
                            )
                        },
                        second = {
                            editor.EditorTextField(
                                value = editor.apiVersion,
                                onValueChange = onApiVersionChanged,
                                label = R.string.server_config_api_version_label,
                                modifier = Modifier.focusRequester(versionFocus),
                                next = labelFocus.firstOrNull(),
                                enabled = !isSaving,
                            )
                        },
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.server_config_endpoints_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = stringResource(R.string.server_config_endpoints_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                editor.endpoints.forEachIndexed { index, endpoint ->
                    key(endpoint.editorId) {
                        EndpointEditorCard(
                            editor = editor,
                            index = index,
                            labelFocus = labelFocus[index],
                            urlErrorTarget = errorTarget(ServerField.Url(endpoint.editorId)),
                            nextLabelFocus = labelFocus.getOrNull(index + 1),
                            enabled = !isSaving,
                            onLabelChanged = { onEndpointLabelChanged(endpoint.editorId, it) },
                            onUrlChanged = { onEndpointUrlChanged(endpoint.editorId, it) },
                            onMove = { onMoveEndpoint(endpoint.editorId, it) },
                            onRemove = { onRemoveEndpoint(endpoint.editorId) },
                            onTest = {
                                focusManager.clearFocus()
                                onTestEndpoint(endpoint.editorId)
                            },
                        )
                    }
                }

                TextButton(onClick = onAddEndpoint, enabled = !isSaving) {
                    Text(stringResource(R.string.server_config_add_endpoint))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            onSaveServer()
                        },
                        enabled = !isSaving,
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            if (editor.serverId == 0L) {
                                stringResource(R.string.server_config_save_server)
                            } else {
                                stringResource(R.string.server_config_save_changes)
                            },
                        )
                    }
                    TextButton(
                        onClick = onDismissEditor,
                        enabled = !isSaving,
                    ) {
                        Text(stringResource(R.string.server_config_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerEditorState.EditorTextField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    next: FocusRequester?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    field: ServerField? = null,
    @StringRes placeholder: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val error = field?.let(errors::get)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        placeholder = placeholder?.let { { Text(stringResource(it)) } },
        isError = error != null,
        supportingText = error?.let { { Text(it.asString()) } },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            autoCorrectEnabled = false,
            imeAction = if (next == null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { next?.requestFocus() }),
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        singleLine = true,
    )
}

@Composable
private fun ResponsiveFieldPair(
    compact: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    if (compact) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            first()
            second()
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                first()
            }
            Box(modifier = Modifier.weight(1f)) {
                second()
            }
        }
    }
}

@Composable
private fun EndpointEditorCard(
    editor: ServerEditorState,
    index: Int,
    labelFocus: FocusRequester,
    urlErrorTarget: Modifier,
    nextLabelFocus: FocusRequester?,
    enabled: Boolean,
    onLabelChanged: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onTest: () -> Unit,
) {
    val endpoint = editor.endpoints[index]
    val multiple = editor.endpoints.size > 1
    val urlFocus = remember { FocusRequester() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = serverTonalContainerColor(),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.server_config_endpoint_number, index + 1),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (multiple) {
                    IconButton(onClick = { onMove(-1) }, enabled = enabled && index > 0) {
                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.server_config_move_up))
                    }
                    IconButton(onClick = { onMove(1) }, enabled = enabled && index < editor.endpoints.lastIndex) {
                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.server_config_move_down))
                    }
                }
            }

            editor.EditorTextField(
                value = endpoint.label,
                onValueChange = onLabelChanged,
                modifier = Modifier.focusRequester(labelFocus),
                label = R.string.server_config_endpoint_label,
                placeholder = R.string.server_config_endpoint_label_placeholder,
                next = urlFocus,
                enabled = enabled,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (preset in listOf("LAN", "WAN", "Tailscale")) {
                    FilterChip(
                        selected = endpoint.label == preset,
                        onClick = { onLabelChanged(if (endpoint.label == preset) "" else preset) },
                        label = { Text(preset) },
                        enabled = enabled,
                    )
                }
            }
            if (endpoint.canRestoreAutomaticLabel(index)) {
                TextButton(onClick = { onLabelChanged("") }, enabled = enabled) {
                    Text(stringResource(R.string.server_config_use_automatic_label))
                }
            }

            editor.EditorTextField(
                field = ServerField.Url(endpoint.editorId),
                value = endpoint.baseUrl,
                onValueChange = onUrlChanged,
                modifier = urlErrorTarget.focusRequester(urlFocus),
                label = R.string.server_config_base_url,
                placeholder = R.string.server_config_base_url_placeholder,
                keyboardType = KeyboardType.Uri,
                next = nextLabelFocus,
                enabled = enabled,
            )

            ConnectionStateBanner(
                testState = endpoint.testState,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onTest,
                    enabled = enabled && endpoint.testState !is EndpointConnectionState.Testing,
                ) {
                    if (endpoint.testState is EndpointConnectionState.Testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.server_config_testing))
                    } else {
                        Text(stringResource(R.string.server_config_test))
                    }
                }

                if (multiple) {
                    TextButton(
                        onClick = onRemove,
                        enabled = enabled,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.server_config_remove))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionStateBanner(
    testState: EndpointConnectionState,
) {
    when (testState) {
        EndpointConnectionState.Idle -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    text = stringResource(R.string.server_config_no_test_run),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is EndpointConnectionState.Testing -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.tertiaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.server_config_contacting_endpoint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        is EndpointConnectionState.Success -> {
            val serverVersion = testState.serverVersion
            val serverApiText = if (!serverVersion.isNullOrBlank()) {
                stringResource(R.string.server_config_server_api_version, serverVersion)
            } else {
                null
            }
            val successText = listOfNotNull(
                stringResource(R.string.server_config_connection_successful),
                serverApiText,
                stringResource(R.string.server_config_latency_ms_sentence, testState.latencyMs),
            ).joinToString(" ")
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = successText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        is EndpointConnectionState.Failure -> {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        text = testState.summary.asString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    testState.diagnostics?.let { diagnostics ->
                        var expanded by remember(testState) { mutableStateOf(false) }
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(stringResource(R.string.server_config_diagnostics))
                            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                        }
                        if (expanded) {
                            Text(
                                text = diagnostics.asString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ServerConfigScreenPreview() {
    SakiAndroidTheme {
        ServerConfigScreen(
            uiState = ServerConfigUiState(
                serversLoaded = true,
                servers = listOf(
                    ServerConfig(
                        id = 1,
                        name = "Home",
                        username = "nemo",
                        password = "secret",
                        clientName = "Saki.Android",
                        apiVersion = "1.16.1",
                        endpoints = listOf(
                            ServerEndpoint(
                                id = 1,
                                label = "LAN",
                                baseUrl = "http://192.168.1.50:4533",
                            ),
                            ServerEndpoint(
                                id = 2,
                                label = "WAN",
                                baseUrl = "https://music.example.com",
                            ),
                        ),
                    ),
                ),
                editor = ServerEditorState(
                    name = "Studio",
                    username = "nemo",
                    password = "secret",
                    endpoints = listOf(
                        ServerEndpointEditorState(
                            editorId = 1,
                            label = "LAN",
                            baseUrl = "http://192.168.1.10:4040",
                            testState = EndpointConnectionState.Success(serverVersion = "1.16.1", latencyMs = 12),
                        ),
                        ServerEndpointEditorState(
                            editorId = 2,
                            label = "WAN",
                            baseUrl = "https://music.example.com",
                            testState = EndpointConnectionState.Failure(org.hdhmc.saki.presentation.UiText.dynamic("HTTP 401")),
                        ),
                    ),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            activeServerId = 1L,
            onSelectServer = {},
            onAddServer = {},
            onEditServer = {},
            onDeleteServer = {},
            onDismissEditor = {},
            onNameChanged = {},
            onUsernameChanged = {},
            onPasswordChanged = {},
            onClientNameChanged = {},
            onApiVersionChanged = {},
            onAddEndpoint = {},
            onRemoveEndpoint = {},
            onMoveEndpoint = { _, _ -> },
            onEndpointLabelChanged = { _, _ -> },
            onEndpointUrlChanged = { _, _ -> },
            onTestEndpoint = {},
            onSaveServer = {},
        )
    }
}
