package com.minillm.keyboard.vocabulary

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Loads and stores word lists in internal application storage:
 *
 *   /data/data/com.minillm.keyboard/files/words_th.txt
 *   /data/data/com.minillm.keyboard/files/words_en.txt
 *
 * On first launch the bundled asset is copied to internal storage. Users can
 * replace the file by importing a UTF-8 text file from the settings screen.
 * File parsing and index building always run on a background thread; the
 * published [VocabularyIndex] is immutable and read without locking.
 */
class VocabularyRepository(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "minikeyboard-vocab").apply { isDaemon = true }
    }

    @Volatile private var thaiIndex: VocabularyIndex? = null
    @Volatile private var englishIndex: VocabularyIndex? = null
    private val loading = HashSet<VocabularyLanguage>()

    fun get(language: VocabularyLanguage): VocabularyIndex? =
        if (language == VocabularyLanguage.THAI) thaiIndex else englishIndex

    fun fileFor(language: VocabularyLanguage): File = File(appContext.filesDir, language.fileName)

    /** Load from internal storage if not loaded yet; [onLoaded] is invoked on the main thread. */
    fun ensureLoaded(language: VocabularyLanguage, onLoaded: (() -> Unit)? = null) {
        if (get(language) != null) {
            if (onLoaded != null) mainHandler.post(onLoaded)
            return
        }
        val shouldStart = synchronized(loading) { loading.add(language) }
        if (!shouldStart) {
            if (onLoaded != null) mainHandler.post(onLoaded)
            return
        }
        executor.execute {
            try {
                val index = buildIndex(language)
                publish(language, index)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load vocabulary for $language", t)
                publish(language, VocabularyIndex.empty(language))
            } finally {
                synchronized(loading) { loading.remove(language) }
            }
            if (onLoaded != null) mainHandler.post(onLoaded)
        }
    }

    /** Force a reload from disk for both languages. */
    fun reloadAll(onFinished: (() -> Unit)? = null) {
        executor.execute {
            for (language in VocabularyLanguage.entries) {
                try {
                    publish(language, buildIndex(language))
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to reload vocabulary for $language", t)
                    publish(language, VocabularyIndex.empty(language))
                }
            }
            if (onFinished != null) mainHandler.post(onFinished)
        }
    }

    /** Replace a word file with UTF-8 content from [input]. The stream is closed by this method. */
    fun importWords(
        language: VocabularyLanguage,
        input: InputStream,
        onFinished: (ImportResult) -> Unit
    ) {
        executor.execute {
            val result = try {
                val file = fileFor(language)
                val tmp = File(appContext.filesDir, language.fileName + ".tmp")
                var lines = 0
                input.use { ins ->
                    InputStreamReader(ins, Charsets.UTF_8).buffered().use { reader ->
                        OutputStreamWriter(FileOutputStream(tmp), Charsets.UTF_8).use { writer ->
                            val buffer = CharArray(8192)
                            while (true) {
                                val n = reader.read(buffer)
                                if (n < 0) break
                                writer.write(buffer, 0, n)
                            }
                            lines = 0
                        }
                    }
                }
                if (!tmp.exists() || tmp.length() == 0L) {
                    tmp.delete()
                    ImportResult(false, 0, "The selected file is empty.")
                } else {
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                        tmp.delete()
                    }
                    val index = buildIndex(language)
                    publish(language, index)
                    ImportResult(true, index.size, "Loaded ${index.size} words into ${language.fileName}.")
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Import failed for $language", t)
                ImportResult(false, 0, "Import failed: ${t.message ?: t.javaClass.simpleName}")
            }
            mainHandler.post { onFinished(result) }
        }
    }

    /** Delete the user file and restore the bundled word list. */
    fun resetToBundled(language: VocabularyLanguage, onFinished: (ImportResult) -> Unit) {
        executor.execute {
            val result = try {
                val file = fileFor(language)
                if (file.exists()) file.delete()
                val index = buildIndex(language)
                publish(language, index)
                ImportResult(true, index.size, "Restored bundled ${language.fileName} (${index.size} words).")
            } catch (t: Throwable) {
                Log.w(TAG, "Reset failed for $language", t)
                ImportResult(false, 0, "Reset failed: ${t.message ?: t.javaClass.simpleName}")
            }
            mainHandler.post { onFinished(result) }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun publish(language: VocabularyLanguage, index: VocabularyIndex) {
        if (language == VocabularyLanguage.THAI) thaiIndex = index else englishIndex = index
    }

    private fun buildIndex(language: VocabularyLanguage): VocabularyIndex {
        val file = fileFor(language)
        if (!file.exists() || file.length() == 0L) {
            copyAssetToFile(language)
        }
        if (!file.exists() || file.length() == 0L) {
            return VocabularyIndex.empty(language)
        }
        return FileInputStream(file).use { ins ->
            BufferedReader(InputStreamReader(ins, Charsets.UTF_8), 16 * 1024).use { reader ->
                buildFromReader(reader, language)
            }
        }
    }

    private fun buildFromReader(reader: BufferedReader, language: VocabularyLanguage): VocabularyIndex {
        val lines = generateSequence { reader.readLine() }
        return VocabularyIndex.fromLines(lines, language)
    }

    private fun copyAssetToFile(language: VocabularyLanguage) {
        try {
            appContext.assets.open(language.assetName).use { ins ->
                val tmp = File(appContext.filesDir, language.fileName + ".tmp")
                FileOutputStream(tmp).use { out -> ins.copyTo(out) }
                val dest = fileFor(language)
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Bundled asset ${language.assetName} could not be copied", t)
        }
    }

    class ImportResult(
        @JvmField val success: Boolean,
        @JvmField val wordCount: Int,
        @JvmField val message: String
    )

    companion object {
        private const val TAG = "MiniKeyboardVocab"
    }
}
