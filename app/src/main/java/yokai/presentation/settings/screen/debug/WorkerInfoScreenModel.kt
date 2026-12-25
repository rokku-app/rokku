package yokai.presentation.settings.screen.debug

import android.app.Application
import androidx.lifecycle.asFlow
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.tachiyomi.util.lang.toDateTimestampString
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class WorkerInfoScreenModel : ScreenModel {
    private val workManager by lazy { WorkManager.getInstance(Injekt.get<Application>()) }

    val finished by lazy {
        workManager
            .getWorkInfosLiveData(
                WorkQuery.fromStates(
                    WorkInfo.State.SUCCEEDED,
                    WorkInfo.State.FAILED,
                    WorkInfo.State.CANCELLED,
                ),
            )
            .asFlow()
            .map(::constructString)
            .stateIn(screenModelScope, SharingStarted.WhileSubscribed(), "")
    }

    val running by lazy {
        workManager
            .getWorkInfosLiveData(WorkQuery.fromStates(WorkInfo.State.RUNNING))
            .asFlow()
            .map(::constructString)
            .stateIn(screenModelScope, SharingStarted.WhileSubscribed(), "")
    }

    val enqueued by lazy {
        workManager
            .getWorkInfosLiveData(WorkQuery.fromStates(WorkInfo.State.ENQUEUED))
            .asFlow()
            .map(::constructString)
            .stateIn(screenModelScope, SharingStarted.WhileSubscribed(), "")
    }

    private fun constructString(list: List<WorkInfo>) = buildString {
        if (list.isEmpty()) {
            appendLine("-")
        } else {
            val newList = list.toList()
            newList.forEach { workInfo ->
                appendLine("Id: ${workInfo.id}")
                appendLine("Tags:")
                workInfo.tags.forEach {
                    appendLine(" - $it")
                }
                appendLine("State: ${workInfo.state}")
                if (workInfo.state == WorkInfo.State.ENQUEUED) {
                    val timestamp = LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(workInfo.nextScheduleTimeMillis),
                        ZoneId.systemDefault(),
                    )
                        .toDateTimestampString(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT))
                    appendLine("Next scheduled run: $timestamp")
                    appendLine("Attempt #${workInfo.runAttemptCount + 1}")
                }
                appendLine()
            }
        }
    }
}
