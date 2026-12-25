package yokai.presentation.settings.screen.debug

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import eu.kanade.tachiyomi.data.backup.models.Backup
import kotlinx.serialization.protobuf.schema.ProtoBufSchemaGenerator
import yokai.util.Screen

class BackupSchemaScreen : Screen() {

    @Composable
    override fun Content() {
        val schema = remember { ProtoBufSchemaGenerator.generateSchemaText(Backup.serializer().descriptor) }
        DebugTextScreen(title = TITLE, items = listOf(DebugText(schema)), textToCopy = schema)
    }

    companion object {
        const val TITLE = "Backup file schema"
    }
}
