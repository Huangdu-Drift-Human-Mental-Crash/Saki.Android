package org.hdhmc.saki.presentation.serverconfig

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.ConnectionTestRequest
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.ServerConnectionTester
import org.hdhmc.saki.ui.theme.SakiAndroidTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ServerConfigRestorationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val profile = ServerConfig(
        1, "Music", "user", "pass", endpoints = listOf(ServerEndpoint(1, "Home", "https://home.invalid")),
    )
    private val servers = MutableStateFlow(listOf(profile))
    private val model = ServerConfigViewModel(
        object : ServerConfigRepository {
            override fun observeServerConfigs() = servers
            override suspend fun getServerConfig(serverId: Long) = servers.value.find { it.id == serverId }
            override suspend fun saveServerConfig(config: ServerConfig): Long {
                servers.value = listOf(config.copy(id = 1))
                return 1
            }
            override suspend fun deleteServerConfig(serverId: Long) {
                servers.value = servers.value.filterNot { it.id == serverId }
            }
        },
        object : ServerConnectionTester {
            override suspend fun testConnection(request: ConnectionTestRequest) = error("Unexpected connection test")
        },
    )
    private var closed = false

    @After
    fun cancelModel() = model.viewModelScope.cancel()

    private fun openManager(): StateRestorationTester = StateRestorationTester(compose).also { restoration ->
        restoration.setContent {
            SakiAndroidTheme {
                ServerConfigRoute(null, {}, { closed = true }, Modifier.heightIn(max = 520.dp), viewModel = model)
            }
        }
        compose.waitForIdle()
    }

    private fun text(resource: Int) = compose.activity.getString(resource)

    private fun editorScroll(): Float {
        val editor = compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(text(R.string.server_config_advanced))))
        val range = editor.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        return compose.runOnIdle { range.value() }
    }

    @Test
    fun deletingLastProfileThenRestoringDoesNotReopenSetupOrStopFirstSaveCollection() {
        val restoration = openManager()
        val delete = hasText(text(R.string.server_config_delete)) and hasClickAction()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(delete)
        compose.onNode(delete).performClick()
        compose.onNode(delete and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(text(R.string.server_config_new_server)).assertDoesNotExist()
        compose.runOnIdle {
            assertTrue(model.uiState.value.servers.isEmpty())
            assertNull(model.uiState.value.editor)
        }
        val create = hasText(text(R.string.server_config_create_server))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(create)
        compose.onNode(create).performClick()
        compose.runOnIdle {
            val endpointId = checkNotNull(model.uiState.value.editor).endpoints.single().editorId
            model.updateServerName(profile.name)
            model.updateUsername(profile.username)
            model.updatePassword(profile.password)
            model.updateEndpointUrl(endpointId, profile.endpoints.single().baseUrl)
            model.saveServer()
        }
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun reopeningDuringExitResetsVisibilityAdvancedAndScroll() {
        val restoration = openManager()
        compose.runOnIdle { model.editServer(profile.id) }
        val show = text(R.string.server_config_show_password)
        val hide = text(R.string.server_config_hide_password)
        val client = text(R.string.server_config_client_name)
        compose.onNodeWithContentDescription(show).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.server_config_advanced)).performScrollTo().performClick()
        compose.onNodeWithContentDescription(hide).assertExists()
        compose.onNodeWithText(client).assertExists()
        restoration.emulateSavedInstanceStateRestore()
        compose.onNodeWithContentDescription(show).performScrollTo().performClick()
        compose.onNodeWithContentDescription(hide).assertExists()
        compose.onNodeWithText(client).assertExists()
        compose.onNodeWithText(text(R.string.server_config_save_changes)).performScrollTo()
        assertTrue(editorScroll() > 0f)

        compose.mainClock.autoAdvance = false
        try {
            compose.runOnUiThread { model.dismissEditor() }
            compose.mainClock.advanceTimeByFrame()
            compose.runOnUiThread { model.startAddingServer() }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithText(text(R.string.server_config_new_server)).assertIsDisplayed()
        compose.onNodeWithContentDescription(show).assertExists()
        compose.onNodeWithText(client).assertDoesNotExist()
        assertEquals(0f, editorScroll(), 0f)
    }

    @Test
    fun validationScrollRunsOncePerAttemptAcrossRestoration() {
        servers.value = emptyList()
        val restoration = openManager()
        val save = compose.onNodeWithText(text(R.string.server_config_save_server))
        save.performScrollTo().performClick()
        val nameError = compose.onNodeWithText(text(R.string.server_config_error_enter_name), useUnmergedTree = true)
        nameError.assertIsDisplayed()
        save.performScrollTo()
        val scrolled = editorScroll()
        assertTrue(scrolled > 0f)
        restoration.emulateSavedInstanceStateRestore()
        assertEquals(scrolled, editorScroll(), 1f)
        save.performClick()
        nameError.assertIsDisplayed()
        assertTrue(editorScroll() < scrolled)
    }
}
