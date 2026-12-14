package ai.slidy.retrobeat

import ai.slidy.retrobeat.audio.AudioEngine
import ai.slidy.retrobeat.model.Project
import ai.slidy.retrobeat.storage.ProjectStore
import ai.slidy.retrobeat.ui.MainScreen
import ai.slidy.retrobeat.ui.MixerScreen
import ai.slidy.retrobeat.ui.PianoRollScreen
import ai.slidy.retrobeat.ui.PianoRollView
import ai.slidy.retrobeat.ui.PlaylistView
import ai.slidy.retrobeat.ui.Retro
import ai.slidy.retrobeat.ui.SamplesScreen
import ai.slidy.retrobeat.ui.ScopeView
import ai.slidy.retrobeat.ui.showRetroDialog
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {

    private lateinit var store: ProjectStore
    private lateinit var project: Project
    private lateinit var engine: AudioEngine

    private val handler = Handler(Looper.getMainLooper())

    private var activeScope: ScopeView? = null
    private var activeRoll: PianoRollView? = null
    private var activePlaylist: PlaylistView? = null
    private var currentScreen = "main"
    private var backCallback: Any? = null

    private val ticker = object : Runnable {
        override fun run() {
            activeScope?.let {
                it.data = engine.scope
                it.invalidate()
            }
            activeRoll?.invalidate()
            activePlaylist?.invalidate()
            handler.postDelayed(this, 45)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(Retro.DESKTOP))

        store = ProjectStore(this)
        project = store.load()
        engine = AudioEngine(project, store.samplesDir)
        engine.preloadAsync()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback { handleBack() }
            backCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                callback
            )
        }

        showMainScreen()
        handler.post(ticker)
    }

    private fun showScreen(content: View) {
        val wrapper = FrameLayout(this)
        wrapper.setBackgroundColor(Retro.DESKTOP)
        val pad = Retro.dpInt(this, 4f)
        wrapper.setPadding(pad, pad, pad, pad)
        wrapper.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(wrapper)
    }

    // ---------------------------------------------------------------- Screens

    private fun showMainScreen() {
        currentScreen = "main"
        activeRoll = null
        activePlaylist = null
        activeScope = null

        val screen = MainScreen(
            this,
            project,
            engine,
            onPlay = { togglePlay(true) },
            onOpenPianoRoll = { openPianoRoll() },
            onOpenMixer = { showMixerScreen() },
            onOpenSamples = { showSamplesScreen() },
            onAddPattern = { addPattern() },
            onSelectPattern = { index ->
                project.selectedPattern = index
                store.save(project)
                showMainScreen()
            },
            onPlaylistChanged = { store.save(project) }
        )

        activeScope = screen.scopeView
        activePlaylist = screen.playlistView
        showScreen(screen)
    }

    private fun showPianoRollScreen(pattern: ai.slidy.retrobeat.model.Pattern) {
        currentScreen = "piano"
        activeScope = null
        activePlaylist = null

        val screen = PianoRollScreen(
            this,
            project,
            engine,
            pattern,
            onPlay = { togglePlay(false) },
            onClose = {
                store.save(project)
                showMainScreen()
            },
            onChanged = { store.save(project) }
        )

        activeRoll = screen.rollView
        showScreen(screen)
    }

    private fun showMixerScreen() {
        currentScreen = "mixer"
        activeScope = null
        activeRoll = null
        activePlaylist = null

        val screen = MixerScreen(
            this,
            project,
            onPlay = { togglePlay(true) },
            onClose = {
                store.save(project)
                showMainScreen()
            },
            onVolumeCommit = { store.save(project) }
        )

        showScreen(screen)
    }

    private fun showSamplesScreen() {
        currentScreen = "samples"
        activeScope = null
        activeRoll = null
        activePlaylist = null

        val screen = SamplesScreen(
            this,
            project,
            onClose = {
                store.save(project)
                showMainScreen()
            },
            onAdd = { pickAudioFile() }
        )

        showScreen(screen)
    }

    // --------------------------------------------------------------- Actions

    private fun togglePlay(arrangement: Boolean) {
        if (!engine.togglePlay(arrangement)) {
            showRetroDialog(
                this,
                "НЕТ ПАТЕРНОВ.\nСОЗДАЙТЕ ПАТЕРН КНОПКОЙ «+»\nВ ОКНЕ «ПАТЕРНЫ»."
            )
        }
    }

    private fun openPianoRoll() {
        if (project.patterns.isEmpty()) {
            showRetroDialog(
                this,
                "СНАЧАЛА СОЗДАЙТЕ ПАТЕРН\nКНОПКОЙ «+» В ОКНЕ «ПАТЕРНЫ»."
            )
            return
        }
        if (project.samples.isEmpty()) {
            showRetroDialog(
                this,
                "В ПРОЕКТЕ НЕТ СЭМПЛОВ.\nДОБАВЬТЕ ИХ В ОКНЕ «СЭМПЛЫ»."
            )
            return
        }
        val pattern = project.currentPattern() ?: return
        showPianoRollScreen(pattern)
    }

    private fun addPattern() {
        project.newPattern()
        store.save(project)
        showMainScreen()
    }

    private fun pickAudioFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        try {
            startActivityForResult(intent, REQUEST_AUDIO)
        } catch (_: Throwable) {
            showRetroDialog(this, "НЕ НАЙДЕНО ПРИЛОЖЕНИЕ\nДЛЯ ВЫБОРА ФАЙЛОВ.")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_AUDIO || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        val displayName = queryDisplayName(uri)

        Toast.makeText(this, "ИМПОРТ: $displayName", Toast.LENGTH_SHORT).show()

        Thread {
            val imported = store.importAudio(uri, displayName)
            runOnUiThread {
                if (imported == null) {
                    showRetroDialog(
                        this,
                        "НЕ УДАЛОСЬ ПРОЧИТАТЬ ФАЙЛ.\nПОДДЕРЖКА: WAV, MP3, OGG, FLAC."
                    )
                } else {
                    val (sample, pcm) = imported
                    project.samples.add(sample)
                    engine.putSample(sample.id, pcm)
                    if (project.selectedSampleId == null) {
                        project.selectedSampleId = sample.id
                    }
                    store.save(project)
                    showSamplesScreen()
                }
            }
        }.start()
    }

    private fun queryDisplayName(uri: Uri): String {
        var name = "sample"
        try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(index) ?: name
                }
            }
        } catch (_: Throwable) {
        }
        return name
    }

    // -------------------------------------------------------------- Lifecycle

    override fun onResume() {
        super.onResume()
        engine.resume()
    }

    override fun onPause() {
        engine.pause()
        store.save(project)
        super.onPause()
    }

    private fun handleBack() {
        if (currentScreen != "main") {
            store.save(project)
            showMainScreen()
        } else {
            finish()
        }
    }

    // Для Android 12 и ниже: системная кнопка/жест "Назад" приходит как KeyEvent.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            handleBack()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            (backCallback as? OnBackInvokedCallback)?.let {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it)
            }
        }
        handler.removeCallbacks(ticker)
        engine.release()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_AUDIO = 1001
    }
}
