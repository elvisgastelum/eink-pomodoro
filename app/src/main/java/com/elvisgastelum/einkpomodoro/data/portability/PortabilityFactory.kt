package com.elvisgastelum.einkpomodoro.data.portability

import android.content.ContentResolver
import android.net.Uri
import com.elvisgastelum.einkpomodoro.di.AppContainer
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Exports to and imports from a user-picked document [Uri]. */
interface DataTransfer {
    /** Writes the export file to [uri], replacing its content. */
    suspend fun exportTo(uri: Uri): ExportResult

    /** Reads an export file from [uri] and merges it in. */
    suspend fun importFrom(uri: Uri): ImportResult
}

/** [DataTransfer] over a [ContentResolver]; an unopenable document is a failure, never a crash. */
class UriDataTransfer(
    private val contentResolver: ContentResolver,
    private val portability: DataPortability,
) : DataTransfer {
    override suspend fun exportTo(uri: Uri): ExportResult = withContext(Dispatchers.IO) {
        try {
            val stream = contentResolver.openOutputStream(uri, "wt") ?: return@withContext ExportResult.Failed
            stream.use { portability.export(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileNotFoundException) {
            ExportResult.Failed
        } catch (_: SecurityException) {
            ExportResult.Failed
        } catch (_: IOException) {
            ExportResult.Failed
        }
    }

    override suspend fun importFrom(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
        try {
            val stream = contentResolver.openInputStream(uri) ?: return@withContext ImportResult.ReadFailed
            stream.use { portability.import(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: FileNotFoundException) {
            ImportResult.ReadFailed
        } catch (_: SecurityException) {
            ImportResult.ReadFailed
        } catch (_: IOException) {
            ImportResult.ReadFailed
        }
    }
}

/** Builds the [DataTransfer] for the running app from [container]. */
fun dataTransfer(container: AppContainer): DataTransfer = UriDataTransfer(
    container.applicationContext.contentResolver,
    DataPortability(container.labelDao, container.sessionDao, container.settingsRepository, container.clock),
)
