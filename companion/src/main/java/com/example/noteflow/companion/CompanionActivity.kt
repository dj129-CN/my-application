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
import com.example.noteflow.companion.util.CompanionConnectionState
import com.example.noteflow.companion.util.CompanionThemeMode
import com.example.noteflow.companion.util.CompanionTodo
import com.example.noteflow.companion.util.MainAppContract
import com.example.noteflow.companion.util.TodoResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Standalone companion configuration page.
 *
 * It owns no local note/todo data: connection state, todo count and theme are
 * read from the main app's signature-protected TodoContentProvider. A
 * ContentObserver registered on /theme reloads this page when the main theme
 * changes.
 */
class CompanionActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCompanionBinding
    private lateinit var todoResolver: TodoResolver
    private var currentTodos: List<CompanionTodo> = emptyList()
    private var themeObserverRegistered = false

    private val themeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            loadState()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCompanionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        todoResolver = TodoResolver(this)

        binding.refreshButton.setOnClickListener { loadState() }
        binding.retryButton.setOnClickListener { loadState() }
        binding.addTodoButton.setOnClickListener { addSampleTodo() }
        binding.completeAllButton.setOnClickListener { completeAll() }
        binding.openMainButton.setOnClickListener { openMainApp() }
        binding.errorOpenMainButton.setOnClickListener { openMainApp() }
    }

    override fun onStart() {
        super.onStart()
        registerThemeObserver()
    }

    override fun onResume() {
        super.onResume()
        loadState()
    }

    override fun onStop() {
        unregisterThemeObserver()
        super.onStop()
    }

    private fun registerThemeObserver() {
        if (themeObserverRegistered) return
        try {
            contentResolver.registerContentObserver(
                MainAppContract.themeUri,
                false,
                themeObserver,
            )
            themeObserverRegistered = true
        } catch (_: Exception) {
            // A missing provider or a signature mismatch must not break startup.
            themeObserverRegistered = false
        }
    }

    private fun unregisterThemeObserver() {
        if (!themeObserverRegistered) return
        try {
            contentResolver.unregisterContentObserver(themeObserver)
        } catch (_: Exception) {
            // Ignore provider teardown races.
        }
        themeObserverRegistered = false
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
            val result = withContext(Dispatchers.IO) {
                val state = todoResolver.loadConnection()
                val theme = if (state is CompanionConnectionState.Connected ||
                    state == CompanionConnectionState.Empty
                ) {
                    runCatching { todoResolver.queryTheme() }
                        .getOrDefault(CompanionThemeMode.UNKNOWN)
                } else {
                    CompanionThemeMode.UNKNOWN
                }
                state to theme
            }
            if (isFinishing || isDestroyed) return@launch
            render(result.first, result.second)
        }
    }

    private fun render(state: CompanionConnectionState, theme: CompanionThemeMode) {
        binding.progress.isVisible = false
        binding.themeValue.setText(theme.labelRes)

        when (state) {
            CompanionConnectionState.MainNotInstalled -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_not_installed_title)
                binding.statusDetail.setText(R.string.companion_error_not_installed_detail)
                showError(
                    title = R.string.companion_error_not_installed_title,
                    detail = R.string.companion_error_not_installed_detail,
                    canOpenMain = false,
                )
            }

            CompanionConnectionState.PermissionDenied -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_permission_title)
                binding.statusDetail.setText(R.string.companion_error_permission_detail)
                showError(
                    title = R.string.companion_error_permission_title,
                    detail = R.string.companion_error_permission_detail,
                    canOpenMain = true,
                )
            }

            CompanionConnectionState.Empty -> {
                currentTodos = emptyList()
                binding.statusTitle.setText(R.string.companion_error_empty_title)
                binding.statusDetail.setText(R.string.companion_error_empty_detail)
                showConnected(theme, empty = true)
            }

            is CompanionConnectionState.Connected -> {
                currentTodos = state.todos
                binding.statusTitle.setText(R.string.companion_status_connected)
                binding.statusDetail.setText(R.string.companion_status_connected_detail)
                showConnected(theme, empty = false)
            }

            CompanionConnectionState.Error -> {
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

        if (state is CompanionConnectionState.Connected ||
            state == CompanionConnectionState.Empty
        ) {
            applyTheme(theme)
        }
    }

    private fun showConnected(theme: CompanionThemeMode, empty: Boolean) {
        binding.statusTitle.isVisible = true
        binding.statusDetail.isVisible = true
        binding.themeValue.setText(theme.labelRes)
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
                    todoResolver.insertTodo(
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
                onFailure = { error ->
                    showOperationError(error)
                },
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
                        todoResolver.updateTodoCompletion(todo.id, completed = true)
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
}
