package yokai.presentation.settings.screen.debug

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.rememberScreenModel
import yokai.util.Screen

class WorkerInfoScreen : Screen() {

    @Composable
    override fun Content() {
        val screenModel = rememberScreenModel { WorkerInfoScreenModel() }
        val enqueued by screenModel.enqueued.collectAsState()
        val finished by screenModel.finished.collectAsState()
        val running by screenModel.running.collectAsState()

        DebugTextScreen(
            title = TITLE,
            items = listOf(
                DebugText("Enqueued", isHeader = true),
                DebugText(enqueued),
                DebugText("Finished", isHeader = true),
                DebugText(finished),
                DebugText("Running", isHeader = true),
                DebugText(running),
            ),
            textToCopy = "$enqueued\n$finished\n$running",
        )
    }

    companion object {
        const val TITLE = "Worker info"
    }
}
