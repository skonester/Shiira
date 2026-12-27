package com.skonester.shiira.browser.arc.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.EaselItem
import com.skonester.shiira.browser.arc.EaselType
import com.skonester.shiira.browser.arc.EaselView
import com.skonester.shiira.browser.arc.LinkDestination
import com.skonester.shiira.browser.arc.LinkRouting
import com.skonester.shiira.browser.arc.MediaCommand
import com.skonester.shiira.browser.arc.RouteRule
import com.skonester.shiira.browser.arc.SplitView
import com.skonester.shiira.browser.arc.TabMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ArcScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val spaces = listOf(ArcSpace("home", "Home", "🏠", 0xFF8877EEL, 0), ArcSpace("work", "Work", "💼", 0xFF55AAEEL, 1))

    private fun showRouting(start: LinkRouting): () -> LinkRouting {
        var routing by mutableStateOf(start)
        compose.setContent {
            MaterialTheme {
                LinkRoutingScreen(routing, spaces, onBack = {}, onSave = { routing = it }, onOpenDefaultBrowser = {})
            }
        }
        return { routing }
    }

    private fun scrollTo(tag: String) = compose.onNodeWithTag("arc_route_list").performScrollToNode(hasTestTag(tag))

    // The dialog for one rule is not opened here: with a text field in it, the test never goes idle.
    @Test
    fun rulesCanBeMovedAndRemoved() {
        val github = RouteRule("github.com", LinkDestination.Space("work"))
        val example = RouteRule("example.com", LinkDestination.Little)
        val routing = showRouting(LinkRouting(rules = listOf(github, example)))

        scrollTo("arc_route_up")
        compose.onNodeWithTag("arc_route_up").performClick()
        assertEquals(listOf(example, github), routing().rules)

        compose.onAllNodesWithTag("arc_route_remove")[0].performClick()
        assertEquals(listOf(github), routing().rules)
    }

    @Test
    fun tryingAnAddressShowsWhereItOpens() {
        showRouting(LinkRouting(rules = listOf(RouteRule("github.com", LinkDestination.Space("work")))))
        compose.onNodeWithTag("arc_route_list").performScrollToNode(hasTestTag("arc_route_try_result"))
        compose.onNodeWithTag("arc_route_try").performTextInput("docs.github.com/en")
        compose.onNodeWithTag("arc_route_try_result").assertTextEquals("Opens in: 💼 Work (rule github.com)")
        compose.onNodeWithTag("arc_route_try").performTextReplacement("example.com")
        compose.onNodeWithTag("arc_route_try_result").assertTextEquals("No rule matches. Opens in: A normal tab")
        compose.onNodeWithTag("arc_route_try").performTextReplacement("file:///etc")
        compose.onNodeWithTag("arc_route_try_result").assertTextEquals("Enter a web address")
    }

    @Test
    fun twoFingersZoomTheEaselAndLeaveItsItemsAlone() {
        val box = EaselItem("box", EaselType.RECT, 20f, 20f, 100f, 100f)
        var items by mutableStateOf(listOf(box))
        var savedView = EaselView()
        val state = EaselState(EaselView(), { items }, { items = it }, { savedView = it })
        val noPicture: (String) -> Bitmap? = { null }
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(400.dp)) {
                    EaselCanvas(items, state, EaselPainter(), noPicture, {}, {}, {}, Modifier.fillMaxSize())
                }
            }
        }
        // The first finger lands on the box, and must not move it once the second one comes down.
        compose.onNodeWithTag("arc_easel_canvas").performTouchInput {
            down(0, Offset(width * 0.15f, height * 0.15f))
            moveBy(0, Offset(30f, 30f))
            down(1, Offset(width * 0.5f, height * 0.5f))
            repeat(5) {
                updatePointerBy(1, Offset(width * 0.07f, height * 0.07f))
                move()
            }
            up(1)
            up(0)
        }
        compose.waitForIdle()
        assertEquals(listOf(box), items)
        assertTrue("zoom is ${state.view.zoom}", state.view.zoom > 1.4f)
        assertEquals(state.view, savedView)
    }

    @Test
    fun oneFingerDrawsOneLine() {
        var items by mutableStateOf(emptyList<EaselItem>())
        val state = EaselState(EaselView(), { items }, { items = it }, {}).apply { tool = EaselTool.PEN }
        val noPicture: (String) -> Bitmap? = { null }
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(400.dp)) {
                    EaselCanvas(items, state, EaselPainter(), noPicture, {}, {}, {}, Modifier.fillMaxSize())
                }
            }
        }
        compose.onNodeWithTag("arc_easel_canvas").performTouchInput {
            down(Offset(50f, 50f))
            repeat(6) { moveBy(Offset(20f, 10f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals(1, items.size)
        assertEquals(EaselType.PEN, items.single().type)
        assertEquals(120f, items.single().width, 6f)
    }

    @Test
    fun draggingTheBarResizesTheSplit() {
        val split = SplitView("a", "b")
        var ratio = 0f
        var opened = 0
        compose.setContent {
            MaterialTheme {
                SplitArea(split, "a", null, onSelect = {}, onResize = { ratio = it }, onMenu = { opened++ }) { Text("page $it") }
            }
        }
        compose.onNodeWithText("page a").assertExists()
        compose.onNodeWithText("page b").assertExists()
        compose.onNodeWithTag("arc_split_divider").performClick()
        assertEquals(1, opened)
        compose.onNodeWithTag("arc_split_divider").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 20f)) }
            up()
        }
        compose.waitForIdle()
        assertTrue("ratio is $ratio", ratio > 0.55f)
        assertEquals(1, opened)
    }

    @Test
    fun theMiniPlayerSendsItsCommands() {
        val sent = mutableListOf<MediaCommand>()
        var sought = -1L
        var isCompact by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                MiniPlayer(
                    TabMedia("a", title = "Song", artist = "Band", durationMs = 90_000L, positionMs = 30_000L, reportedAt = 1L, isPlaying = false),
                    tab = null, isMuted = false, compact = isCompact,
                    onOpen = {}, onCommand = { sent += it }, onSeek = { sought = it }, onDismiss = {}
                )
            }
        }
        compose.onNode(hasText("0:30 / 1:30 · Band"), useUnmergedTree = true).assertExists()
        listOf("play_pause", "back", "forward", "mute").forEach { compose.onNodeWithTag("arc_media_$it").performClick() }
        assertEquals(listOf(MediaCommand.PLAY_PAUSE, MediaCommand.BACK, MediaCommand.FORWARD, MediaCommand.MUTE), sent)
        compose.onNodeWithTag("arc_media_seek").performSemanticsAction(SemanticsActions.SetProgress) { it(60_000f) }
        assertEquals(60_000L, sought)
        isCompact = true
        compose.onNodeWithTag("arc_media_seek").assertDoesNotExist()
        compose.onNodeWithTag("arc_media_play_pause").assertExists()
    }
}
