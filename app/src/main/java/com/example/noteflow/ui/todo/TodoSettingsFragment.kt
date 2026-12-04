package com.example.noteflow.ui.todo

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.noteflow.R
import com.example.noteflow.databinding.FragmentTodoSettingsBinding
import com.example.noteflow.ui.common.appContainer
import com.example.noteflow.util.BackupExporter
import com.example.noteflow.util.PermissionStatus
import com.example.noteflow.util.ThemeManager
import com.example.noteflow.util.ThemeMode
import com.example.noteflow.util.ThemePreferences
import com.example.noteflow.widget.WidgetRefreshManager
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TodoSettingsFragment : Fragment() {

    private var _binding: FragmentTodoSettingsBinding? = null
    private val binding: FragmentTodoSettingsBinding
        get() = checkNotNull(_binding) { "Fragment view has already been destroyed" }

    private lateinit var themePreferences: ThemePreferences

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (_binding == null) return@registerForActivityResult
        renderPermissionState()
        if (!granted) {
            Snackbar.make(
                binding.root,
                R.string.permission_notification_denied_hint,
                Snackbar.LENGTH_LONG,
            ).setAction(R.string.permission_action_settings) {
                openNotificationSettings()
            }.show()
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (_binding == null) return@registerForActivityResult
        renderPermissionState()
        if (granted) {
            exportBackup()
        } else {
            Snackbar.make(
                binding.root,
                R.string.permission_storage_denied_hint,
                Snackbar.LENGTH_LONG,
            ).show()
            exportBackup()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTodoSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        themePreferences = ThemePreferences(requireContext())

        binding.toolbar.setNavigationOnClickListener {
            findNavController().navigateUp()
        }

        binding.themeGroup.check(
            when (themePreferences.mode) {
                ThemeMode.LIGHT -> R.id.themeLightButton
                ThemeMode.DARK -> R.id.themeDarkButton
                ThemeMode.BLUE -> R.id.themeBlueButton
            },
        )

        // Add the listener after the initial check so restoring the state does
        // not trigger an unnecessary activity recreation.
        binding.themeGroup.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.themeLightButton -> ThemeMode.LIGHT
                R.id.themeDarkButton -> ThemeMode.DARK
                R.id.themeBlueButton -> ThemeMode.BLUE
                else -> return@setOnCheckedChangeListener
            }
            if (mode == themePreferences.mode) return@setOnCheckedChangeListener

            ThemeManager.switchTheme(requireActivity(), mode)
        }

        binding.refreshWidgetButton.setOnClickListener {
            WidgetRefreshManager.refreshAll(requireContext())
            Snackbar.make(
                binding.root,
                R.string.todo_settings_widget_refreshed,
                Snackbar.LENGTH_SHORT,
            ).show()
        }

        binding.notificationPermissionButton.setOnClickListener {
            requestNotificationPermission()
        }
        binding.storagePermissionButton.setOnClickListener {
            requestStoragePermission()
        }
        binding.exportBackupButton.setOnClickListener {
            ensureStorageThenExport()
        }

        binding.openCollaborationButton.setOnClickListener {
            findNavController().navigate(R.id.action_todoSettings_to_collaboration)
        }

        binding.openNotesButton.setOnClickListener {
            findNavController().navigate(R.id.action_todoSettings_to_noteList)
        }

        renderPermissionState()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) renderPermissionState()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun renderPermissionState() {
        val context = requireContext()
        val notificationGranted = PermissionStatus.hasNotificationPermission(context)
        binding.notificationPermissionStatus.setText(
            when {
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                    R.string.permission_notification_default
                notificationGranted -> R.string.permission_notification_granted
                else -> R.string.permission_notification_denied
            },
        )
        binding.notificationPermissionButton.setText(
            if (notificationGranted) {
                R.string.permission_action_settings
            } else {
                R.string.permission_action_request
            },
        )

        when {
            !PermissionStatus.requiresLegacyStoragePermission() -> {
                binding.storagePermissionStatus.setText(R.string.permission_storage_not_needed)
                binding.storagePermissionButton.setText(R.string.permission_action_not_needed)
                binding.storagePermissionButton.isEnabled = false
            }
            PermissionStatus.hasLegacyStoragePermission(context) -> {
                binding.storagePermissionStatus.setText(R.string.permission_storage_granted)
                binding.storagePermissionButton.setText(R.string.permission_action_granted)
                binding.storagePermissionButton.isEnabled = false
            }
            else -> {
                binding.storagePermissionStatus.setText(R.string.permission_storage_denied)
                binding.storagePermissionButton.setText(R.string.permission_action_storage)
                binding.storagePermissionButton.isEnabled = true
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionStatus.hasNotificationPermission(requireContext())
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        val context = requireContext()
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        try {
            startActivity(intent)
        } catch (notFound: ActivityNotFoundException) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ),
            )
        }
    }

    private fun requestStoragePermission() {
        if (PermissionStatus.requiresLegacyStoragePermission() &&
            !PermissionStatus.hasLegacyStoragePermission(requireContext())
        ) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    private fun ensureStorageThenExport() {
        if (PermissionStatus.requiresLegacyStoragePermission() &&
            !PermissionStatus.hasLegacyStoragePermission(requireContext())
        ) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            exportBackup()
        }
    }

    private fun exportBackup() {
        val context = requireContext().applicationContext
        val container = appContainer
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val notes = container.database.noteDao().getAll()
                    val todos = container.database.todoDao().queryAllNewestFirst()
                    BackupExporter.export(context, notes, todos)
                }.getOrNull()
            }
            if (_binding == null) return@launch

            val message = when {
                result == null || !result.success -> getString(R.string.permission_export_failed)
                result.usedFallback ->
                    getString(R.string.permission_export_fallback, result.path)
                else -> getString(R.string.permission_export_success, result.path)
            }
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
        }
    }
}
