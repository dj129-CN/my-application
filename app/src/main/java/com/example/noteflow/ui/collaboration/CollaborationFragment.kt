package com.example.noteflow.ui.collaboration

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.noteflow.R
import com.example.noteflow.data.local.CollaborationPreferences
import com.example.noteflow.data.local.CollaborationSnapshotStore
import com.example.noteflow.databinding.FragmentCollaborationBinding
import com.example.noteflow.network.CollaborationApi
import com.example.noteflow.network.CollaborationException
import com.example.noteflow.network.CollaborationRoom
import com.example.noteflow.network.SharedTodo
import com.example.noteflow.provider.TodoContentProvider
import com.example.noteflow.util.WeatherSnapshot
import com.example.noteflow.util.WeatherStore
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CollaborationFragment : Fragment() {

    private var _binding: FragmentCollaborationBinding? = null
    private val binding: FragmentCollaborationBinding
        get() = checkNotNull(_binding) { "Fragment view has already been destroyed" }

    private lateinit var preferences: CollaborationPreferences
    private lateinit var snapshotStore: CollaborationSnapshotStore
    private var pollJob: Job? = null
    private var lastRevision: Long = Long.MIN_VALUE

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentCollaborationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        preferences = CollaborationPreferences(requireContext())
        snapshotStore = CollaborationSnapshotStore(requireContext())

        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        binding.serverUrlInput.setText(preferences.serverUrl)
        binding.memberNameInput.setText(preferences.memberName)
        binding.roomCodeInput.setText(preferences.roomCode.orEmpty())

        binding.weatherRefreshButton.setOnClickListener { refreshWeather(showToast = true) }
        binding.createRoomButton.setOnClickListener { createRoom() }
        binding.joinRoomButton.setOnClickListener { joinRoom() }
        binding.leaveRoomButton.setOnClickListener { leaveRoom() }
        binding.addSharedTodoButton.setOnClickListener { addSharedTodo() }
        binding.refreshRoomButton.setOnClickListener { refreshRoomOnce() }

        val weather = WeatherStore.snapshot(requireContext())
        renderWeather(weather)
        if (weather.source == "fallback") refreshWeather(showToast = false)

        if (preferences.roomCode != null && preferences.memberId != null) {
            binding.collaborationStatus.setText(R.string.collaboration_status_connecting)
        } else {
            renderDisconnected()
        }
    }

    override fun onStart() {
        super.onStart()
        if (::preferences.isInitialized &&
            preferences.roomCode != null &&
            preferences.memberId != null
        ) {
            startPolling()
        }
    }

    override fun onStop() {
        pollJob?.cancel()
        pollJob = null
        super.onStop()
    }

    override fun onDestroyView() {
        pollJob?.cancel()
        pollJob = null
        _binding = null
        super.onDestroyView()
    }

    private fun refreshWeather(showToast: Boolean) {
        binding.weatherRefreshButton.isEnabled = false
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val weather = withContext(Dispatchers.IO) { WeatherStore.refresh(context) }
            TodoContentProvider.notifyWeatherChanged(context)
            if (_binding == null) return@launch
            binding.weatherRefreshButton.isEnabled = true
            renderWeather(weather)
            if (showToast) {
                Snackbar.make(binding.root, R.string.collaboration_weather_refreshed, Snackbar.LENGTH_SHORT)
                    .show()
            }
        }
    }

    private fun renderWeather(weather: WeatherSnapshot) {
        binding.weatherCondition.text = getString(
            R.string.collaboration_weather_condition,
            weather.condition,
            weather.temperatureC,
        )
        binding.weatherDetail.text = getString(
            R.string.collaboration_weather_detail,
            weather.humidity,
            weather.highC,
            weather.lowC,
        )
        binding.weatherForecast.text = weather.forecast.ifBlank {
            getString(R.string.collaboration_weather_unavailable)
        }
        val source = if (weather.source == "fallback") {
            getString(R.string.collaboration_source_fallback)
        } else {
            weather.source
        }
        binding.weatherSource.text = getString(R.string.collaboration_weather_source, source)
    }

    private fun createRoom() {
        val server = binding.serverUrlInput.text?.toString()?.trim().orEmpty()
        val name = binding.memberNameInput.text?.toString()?.trim().orEmpty()
        if (name.isBlank()) {
            binding.collaborationStatus.setText(R.string.collaboration_name_required)
            return
        }
        runNetwork {
            val api = CollaborationApi(server)
            val session = api.createRoom(name)
            preferences.saveSession(server, name, session.room.roomCode, session.memberId)
            withContext(Dispatchers.Main) {
                if (_binding == null) return@withContext
                renderRoom(session.room, forceNotify = true)
                startPolling()
            }
        }
    }

    private fun joinRoom() {
        val server = binding.serverUrlInput.text?.toString()?.trim().orEmpty()
        val name = binding.memberNameInput.text?.toString()?.trim().orEmpty()
        val code = binding.roomCodeInput.text?.toString()?.trim()?.uppercase().orEmpty()
        if (name.isBlank()) {
            binding.collaborationStatus.setText(R.string.collaboration_name_required)
            return
        }
        if (code.isBlank()) {
            binding.collaborationStatus.setText(R.string.collaboration_room_required)
            return
        }
        runNetwork {
            val api = CollaborationApi(server)
            val session = api.joinRoom(code, name)
            preferences.saveSession(server, name, session.room.roomCode, session.memberId)
            withContext(Dispatchers.Main) {
                if (_binding == null) return@withContext
                renderRoom(session.room, forceNotify = true)
                startPolling()
            }
        }
    }

    private fun runNetwork(block: suspend () -> Unit) {
        binding.collaborationStatus.setText(R.string.collaboration_status_connecting)
        binding.createRoomButton.isEnabled = false
        binding.joinRoomButton.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (throwable: Throwable) {
                if (_binding != null) showCollaborationError(throwable)
            } finally {
                if (_binding != null) {
                    binding.createRoomButton.isEnabled = true
                    binding.joinRoomButton.isEnabled = true
                }
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                val code = preferences.roomCode
                val memberId = preferences.memberId
                if (code == null || memberId == null) break
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        CollaborationApi(preferences.serverUrl).fetchRoom(code, memberId)
                    }
                }
                result.onSuccess { room ->
                    if (_binding != null) renderRoom(room)
                }.onFailure { throwable ->
                    if (_binding != null) showCollaborationError(throwable, keepRoom = true)
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun refreshRoomOnce() {
        val code = preferences.roomCode ?: return
        val memberId = preferences.memberId ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    CollaborationApi(preferences.serverUrl).fetchRoom(code, memberId)
                }
            }
            result.onSuccess { room ->
                if (_binding != null) renderRoom(room)
            }.onFailure { throwable ->
                if (_binding != null) showCollaborationError(throwable, keepRoom = true)
            }
        }
    }

    private fun renderRoom(room: CollaborationRoom, forceNotify: Boolean = false) {
        binding.collaborationStatus.text = getString(
            R.string.collaboration_status_connected,
            room.roomCode,
        )
        binding.roomGroup.isVisible = true
        binding.roomCodeValue.text = getString(R.string.collaboration_room_code, room.roomCode)
        binding.membersValue.text = getString(
            R.string.collaboration_members,
            room.members.joinToString("、") { it.name },
        )
        binding.progressValue.text = getString(
            R.string.collaboration_progress,
            room.progress.percent,
            room.progress.completed,
            room.progress.total,
        )
        binding.roomProgress.setProgressCompat(room.progress.percent, true)
        binding.leaveRoomButton.isEnabled = true
        binding.sharedTodoList.removeAllViews()
        binding.sharedTodoEmpty.isVisible = room.todos.isEmpty()
        room.todos.forEach { todo ->
            binding.sharedTodoList.addView(todoRow(todo))
        }

        if (forceNotify || room.revision != lastRevision) {
            lastRevision = room.revision
            snapshotStore.save(room)
            TodoContentProvider.notifyCollaborationChanged(requireContext())
        }
    }

    private fun todoRow(todo: SharedTodo): MaterialCheckBox =
        MaterialCheckBox(requireContext()).apply {
            text = getString(R.string.collaboration_todo_row, todo.title, todo.createdBy)
            isChecked = todo.completed
            setOnCheckedChangeListener { _, checked ->
                updateSharedTodo(todo, checked)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

    private fun addSharedTodo() {
        val title = binding.newTodoInput.text?.toString()?.trim().orEmpty()
        val code = preferences.roomCode ?: return
        val memberId = preferences.memberId ?: return
        if (title.isBlank()) return
        binding.addSharedTodoButton.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    CollaborationApi(preferences.serverUrl).addTodo(code, memberId, title)
                }
            }
            binding.addSharedTodoButton.isEnabled = true
            result.onSuccess { room ->
                binding.newTodoInput.setText("")
                if (_binding != null) renderRoom(room)
            }.onFailure { throwable ->
                if (_binding != null) showCollaborationError(throwable, keepRoom = true)
            }
        }
    }

    private fun updateSharedTodo(todo: SharedTodo, completed: Boolean) {
        val code = preferences.roomCode ?: return
        val memberId = preferences.memberId ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    CollaborationApi(preferences.serverUrl)
                        .setTodoCompleted(code, memberId, todo.id, completed)
                }
            }
            result.onSuccess { room ->
                if (_binding != null) renderRoom(room)
            }.onFailure { throwable ->
                if (_binding != null) {
                    showCollaborationError(throwable, keepRoom = true)
                    refreshRoomOnce()
                }
            }
        }
    }

    private fun leaveRoom() {
        val context = requireContext().applicationContext
        val code = preferences.roomCode
        val memberId = preferences.memberId
        pollJob?.cancel()
        pollJob = null
        viewLifecycleOwner.lifecycleScope.launch {
            if (code != null && memberId != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        CollaborationApi(preferences.serverUrl).leaveRoom(code, memberId)
                    }
                }
            }
            preferences.clearSession()
            snapshotStore.clear()
            TodoContentProvider.notifyCollaborationChanged(context)
            if (_binding != null) {
                renderDisconnected()
                Toast.makeText(requireContext(), R.string.collaboration_leave_done, Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }

    private fun renderDisconnected() {
        binding.roomGroup.isVisible = false
        binding.collaborationStatus.setText(R.string.collaboration_status_disconnected)
        binding.leaveRoomButton.isEnabled = false
    }

    private fun showCollaborationError(throwable: Throwable, keepRoom: Boolean = false) {
        val message = when (throwable) {
            is CollaborationException -> throwable.message.orEmpty()
            else -> throwable.message ?: throwable.javaClass.simpleName
        }
        binding.collaborationStatus.text = getString(R.string.collaboration_error, message)
        if (!keepRoom) binding.roomGroup.isVisible = false
    }

    private companion object {
        const val POLL_INTERVAL_MS = 4_000L
    }
}
