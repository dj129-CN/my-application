package com.example.noteflow.companion

import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.example.noteflow.companion.data.CompanionProviderClient
import com.example.noteflow.companion.databinding.ActivityCompanionBinding
import com.example.noteflow.companion.util.CompanionCollaboration
import com.example.noteflow.companion.util.CompanionThemeMode
import com.example.noteflow.companion.util.CompanionTodo
import com.example.noteflow.companion.util.CompanionWeather
import com.example.noteflow.companion.util.MainAppContract
import com.example.noteflow.companion.util.MainDataResolver
import com.example.noteflow.companion.util.MainDataState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Standalone companion configuration page.
 *
 * It owns no business data: todos, weather, theme and collaboration progress
 * are read from the main app's signature-protected TodoContentProvider. Four
 * ContentObservers (one per URI) reload the page when the main app changes.
 */
class CompanionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCompanionBinding
    private lateinit var resolver: MainDataResolver
    private var currentTodos: List<CompanionTodo> = emptyList()
    private var observersRegistered = false
    private var reloadJob: Job? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    private val todoObserver = reloadObserver()
    private val weatherObserver = reloadObserver()
    private val themeObserver = reloadObserver()
    private val collaborationObserver = reloadObserver()

    private val observerUris = listOf(
        MainAppContract.todosUri to todoObserver,
        MainAppContract.weatherUri to weatherObserver,
        MainAppContract.themeUri to themeObserver,
        MainAppContract.collaborationUri to collaborationObserver,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCompanionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        resolver = MainDataResolver(this)

        binding.refreshButton.setOnClickListener { loadState() }
        binding.retryButton.setOnClickListener { loadState() }
        binding.addTodoButton.setOnClickListener { addSampleTodo() }
        binding.completeAllButton.setOnClickListener { completeAll() }
        binding.openMainButton.setOnClickListener { openMainApp() }
        binding.errorOpenMainButton.setOnClickListener { openMainApp() }
    }

    override fun onStart() {
        super.onStart()
        registerObservers()
    }

    override fun onResume() {
        super.onResume()
        loadState()
    }

    override fun onStop() {
        unregisterObservers()
        reloadJob?.cancel()
        reloadJob = null
        super.onStop()
    }

    private fun reloadObserver(): ContentObserver =
        object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                scheduleReload()
            }
        }

    private fun registerObservers() {
        if (observersRegistered) return
        try {
            observerUris.forEach { (uri, observer) ->
                contentResolver.registerContentObserver(uri, false, observer)
            }
            observersRegistered = true
        } catch (_: Exception) {
            observersRegistered = false
        }
    }

    private fun unregisterObservers() {
        if (!observersRegistered) return
        observerUris.forEach { (_, observer) ->
            runCatching { contentResolver.unregisterContentObserver(observer) }
        }
        observersRegistered = false
    }

    private fun scheduleReload() {
        reloadJob?.cancel()
        reloadJob = lifecycleScope.launch {
            delay(RELOAD_DEBOUNCE_MS)
            loadState()
        }
    }

    private fun loadState() {
        binding.progress.isVisible = true
        binding.statusTitle.isVisible = true
        binding.statusDetail.isVisible = true
        binding.statusTitle.setText(R.string.companion_status_checking)
        binding.statusDetail.setText(R.string.companion_status_checking_detail)
        binding.connectedGroup.isVisible = false
        binding.errorGroup.isVisible = false

        lifecycleScope.launch {
            val state = withContext(Dispatchers.IO) { resolver.loadState() }
            if (isFinishing || isDestroyed) return@launch
            render(state)
        }
    }

    private fun render(state: MainDataState) {
        binding.progress.isVisible = false
        when (state) {
            MainDataState.MainNotInstalled -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_not_installed_title)
                binding.statusDetail.setText(R.string.companion_error_not_installed_detail)
                showError(
                    title = R.string.companion_error_not_installed_title,
                    detail = R.string.companion_error_not_installed_detail,
                    canOpenMain = false,
                )
            }

            MainDataState.PermissionDenied -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_permission_title)
                binding.statusDetail.setText(R.string.companion_error_permission_detail)
                showError(
                    title = R.string.companion_error_permission_title,
                    detail = R.string.companion_error_permission_detail,
                    canOpenMain = true,
                )
            }

            is MainDataState.Empty -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_empty_title)
                binding.statusDetail.setText(R.string.companion_error_empty_detail)
                showConnected(state.weather, state.theme, state.collaboration, empty = true)
            }

            is MainDataState.Connected -> {
                currentTodos = state.todos
                binding.statusTitle.setText(R.string.companion_status_connected)
                binding.statusDetail.setText(R.string.companion_status_connected_detail)
                showConnected(state.weather, state.theme, state.collaboration, empty = false)
            }

            MainDataState.Error -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_generic_title)
                binding.statusDetail.setText(R.string.companion_error_generic_detail)
                showError(
                    title = R.string.companion_error_generic_title,
                    detail = R.string.companion_error_generic_detail,
                    canOpenMain = true,
                )
            }
        }
    }

    private fun showConnected(
        weather: CompanionWeather?,
        theme: CompanionThemeMode,
        collaboration: CompanionCollaboration?,
        empty: Boolean,
    ) {
        binding.statusTitle.isVisible = true
        binding.statusDetail.isVisible = true
        binding.themeValue.setText(theme.labelRes)
        binding.weatherValue.text = if (weather == null) {
            getString(R.string.companion_weather_missing)
        } else {
            getString(
                R.string.companion_weather_value,
                weather.city,
                weather.condition,
                weather.temperatureC,
            )
        }
        binding.collaborationValue.text = if (collaboration == null) {
            getString(R.string.companion_collaboration_missing)
        } else {
            getString(
                R.string.companion_collaboration_value,
                collaboration.percent,
                collaboration.completed,
                collaboration.total,
            )
        }
        binding.connectedGroup.isVisible = true
        binding.errorGroup.isVisible = false
        binding.todoCountValue.text = getString(
            R.string.companion_todo_count_value,
            currentTodos.size,
        )

        val latest = currentTodos.firstOrNull()
        if (latest == null) {
            binding.latestTodoTitle.setText(R.string.companion_latest_todo_empty_title)
            binding.latestTodoDetail.setText(R.string.companion_latest_todo_empty_detail)
        } else {
            binding.latestTodoTitle.text = latest.title
            binding.latestTodoDetail.text = latest.content.ifBlank {
                getString(R.string.companion_latest_todo_no_content)
            }
        }

        binding.addTodoButton.isEnabled = true
        binding.completeAllButton.isEnabled = currentTodos.any { !it.isCompleted } && !empty
        applyTheme(theme)
    }

    private fun showError(title: Int, detail: Int, canOpenMain: Boolean) {
        binding.statusTitle.isVisible = false
        binding.statusDetail.isVisible = false
        binding.connectedGroup.isVisible = false
        binding.errorGroup.isVisible = true
        binding.errorTitle.setText(title)
        binding.errorDetail.setText(detail)
        binding.errorHint.setText(R.string.companion_error_hint)
        binding.errorOpenMainButton.isVisible = canOpenMain
    }

    private fun applyTheme(theme: CompanionThemeMode) {
        if (theme == CompanionThemeMode.UNKNOWN) return
        val desired = if (theme == CompanionThemeMode.DARK) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired)
        }
    }

    private fun addSampleTodo() {
        val sampleTitle = getString(R.string.companion_action_add_todo)
        binding.addTodoButton.isEnabled = false
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    resolver.insertTodo(
                        title = sampleTitle,
                        content = "由拾光贴士通过 ContentResolver 写入主应用",
                    )
                }
            }
            binding.addTodoButton.isEnabled = true
            result.fold(
                onSuccess = {
                    Toast.makeText(
                        this@CompanionActivity,
                        R.string.companion_todo_added,
                        Toast.LENGTH_SHORT,
                    ).show()
                    loadState()
                },
                onFailure = { error -> showOperationError(error) },
            )
        }
    }

    private fun completeAll() {
        val pending = currentTodos.filter { !it.isCompleted }
        if (pending.isEmpty()) {
            Toast.makeText(this, R.string.companion_nothing_to_complete, Toast.LENGTH_SHORT).show()
            return
        }
        binding.completeAllButton.isEnabled = false
        lifecycleScope.launch {
            val completed = withContext(Dispatchers.IO) {
                pending.count { todo ->
                    runCatching {
                        resolver.updateTodoCompletion(todo.id, completed = true)
                    }.getOrDefault(0) > 0
                }
            }
            Toast.makeText(
                this@CompanionActivity,
                getString(R.string.companion_todo_completed, completed),
                Toast.LENGTH_SHORT,
            ).show()
            loadState()
        }
    }

    private fun openMainApp() {
        if (!CompanionProviderClient.openMainApp(this, MainAppContract.TODO_LIST_DEEP_LINK)) {
            Toast.makeText(this, R.string.companion_main_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showOperationError(error: Throwable) {
        val message = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        Toast.makeText(
            this,
            getString(R.string.companion_operation_failed, message),
            Toast.LENGTH_LONG,
        ).show()
        loadState()
    }

    private companion object {
        const val RELOAD_DEBOUNCE_MS = 200L
    }
}
