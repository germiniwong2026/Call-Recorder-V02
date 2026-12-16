package com.example.callrecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private val requiredPermissions = mutableListOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_PHONE_STATE
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    private val readyMessage =
        "Active — recording starts automatically for phone calls.\n\n" +
        "For WhatsApp calls, tap the button below once to enable detection " +
        "(this requires turning on Notification Access manually).\n\n" +
        "Tip: long-press a recording to delete it or save a copy elsewhere."

    // Holds the file the user picked "Save to folder" for, while the
    // system file picker is open, so we know what to copy once they choose
    // a destination.
    private var pendingSaveFile: File? = null

    private val permissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            startWatcherService()
            findViewById<TextView>(R.id.statusText).text = readyMessage
        } else {
            findViewById<TextView>(R.id.statusText).text =
                "Some permissions were denied. The app cannot detect or record calls without them."
        }
        refreshRecordingsList()
    }

    // Opens Android's "Save As" picker so the user can choose literally any
    // folder (Downloads, Google Drive, an SD card, etc.) to save a copy to.
    private val saveLocationLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("audio/mp4")
    ) { destinationUri ->
        val sourceFile = pendingSaveFile
        pendingSaveFile = null
        if (destinationUri != null && sourceFile != null) {
            copyFileToUri(sourceFile, destinationUri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (!hasAllPermissions()) {
            permissionLauncher.launch(requiredPermissions)
        } else {
            startWatcherService()
            findViewById<TextView>(R.id.statusText).text = readyMessage
        }

        findViewById<Button>(R.id.enableWhatsAppButton).setOnClickListener {
            // Notification access can't be requested as a normal runtime
            // permission — the user has to flip it on in this settings screen.
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        refreshRecordingsList()
    }

    override fun onResume() {
        super.onResume()
        refreshRecordingsList()
    }

    private fun startWatcherService() {
        val serviceIntent = Intent(this, CallWatcherService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun hasAllPermissions(): Boolean =
        requiredPermissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun refreshRecordingsList() {
        val dir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "CallRecordings")
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
        val names = files.map { it.name }

        val listView = findViewById<ListView>(R.id.recordingsList)
        listView.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names)

        listView.setOnItemClickListener { _, _, position, _ ->
            playRecording(files[position])
        }

        listView.setOnItemLongClickListener { _, _, position, _ ->
            showRecordingOptions(files[position])
            true // consumed the long-click
        }
    }

    private fun showRecordingOptions(file: File) {
        AlertDialog.Builder(this)
            .setTitle(file.name)
            .setItems(arrayOf("Save to folder…", "Delete")) { _, which ->
                when (which) {
                    0 -> startSaveToFolder(file)
                    1 -> confirmDelete(file)
                }
            }
            .show()
    }

    private fun startSaveToFolder(file: File) {
        pendingSaveFile = file
        saveLocationLauncher.launch(file.name)
    }

    private fun copyFileToUri(sourceFile: File, destinationUri: Uri) {
        try {
            contentResolver.openOutputStream(destinationUri)?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output)
                }
            }
            Toast.makeText(this, "Saved a copy", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Couldn't save the file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete(file: File) {
        AlertDialog.Builder(this)
            .setTitle("Delete recording?")
            .setMessage("${file.name} will be permanently deleted.")
            .setPositiveButton("Delete") { _, _ ->
                if (file.delete()) {
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Couldn't delete the file", Toast.LENGTH_SHORT).show()
                }
                refreshRecordingsList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun playRecording(file: File) {
        val uri: Uri = FileProvider.getUriForFile(
            this,
            "com.example.callrecorder.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "audio/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        try {
            startActivity(Intent.createChooser(intent, "Play recording with"))
        } catch (e: Exception) {
            Toast.makeText(this, "No app found to play audio files", Toast.LENGTH_SHORT).show()
        }
    }
}
