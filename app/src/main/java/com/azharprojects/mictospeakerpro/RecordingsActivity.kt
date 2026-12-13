package com.azharprojects.mictospeakerpro

import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.azharprojects.mictospeakerpro.databinding.ActivityRecordingsBinding
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecordingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRecordingsBinding
    private lateinit var recordingManager: WavRecordingManager
    private lateinit var adapter: RecordingsAdapter

    private var allFiles: List<File> = emptyList()
    private val selectedFiles = mutableSetOf<File>()
    private var currentlyPlayingFile: File? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isUserSeeking = false

    private val seekHandler = Handler(Looper.getMainLooper())
    private val seekRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null && !isUserSeeking) {
                try {
                    if (mp.isPlaying) {
                        val pos = mp.currentPosition
                        binding.seekBarPlayer.progress = pos
                        binding.tvPlayerCurrentTime.text = formatMillis(pos)
                    }
                } catch (_: Exception) {
                }
            }
            if (mediaPlayer != null) {
                seekHandler.postDelayed(this, 250L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRecordingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        recordingManager = WavRecordingManager(this)
        adapter = RecordingsAdapter()

        binding.recyclerRecordings.layoutManager = LinearLayoutManager(this)
        binding.recyclerRecordings.adapter = adapter

        setupListeners()
        loadRecordings()
    }

    private fun loadRecordings(query: String = "") {
        allFiles = recordingManager.getAllRecordings()
        val filtered = if (query.isBlank()) {
            allFiles
        } else {
            allFiles.filter { it.nameWithoutExtension.contains(query, ignoreCase = true) }
        }

        selectedFiles.retainAll(filtered.toSet())
        adapter.submitList(filtered)

        binding.tvEmptyState.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
        binding.recyclerRecordings.visibility = if (filtered.isEmpty()) View.GONE else View.VISIBLE
        updateSelectionUi()
    }

    private fun updateSelectionUi() {
        val count = selectedFiles.size
        if (count > 0) {
            binding.tvHeaderTitle.text = "$count item selected"
            binding.bottomActionBar.visibility = View.VISIBLE
            binding.actionRename.alpha = if (count == 1) 1.0f else 0.4f
            binding.actionRename.isEnabled = count == 1
        } else {
            binding.tvHeaderTitle.text = "Saved Recordings"
            binding.bottomActionBar.visibility = View.GONE
        }
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            if (selectedFiles.isNotEmpty()) {
                selectedFiles.clear()
                adapter.notifyDataSetChanged()
                updateSelectionUi()
            } else {
                finish()
            }
        }

        binding.btnSelectAll.setOnClickListener {
            if (selectedFiles.size == adapter.items.size && adapter.items.isNotEmpty()) {
                selectedFiles.clear()
            } else {
                selectedFiles.addAll(adapter.items)
            }
            adapter.notifyDataSetChanged()
            updateSelectionUi()
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                loadRecordings(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.seekBarPlayer.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    binding.tvPlayerCurrentTime.text = formatMillis(progress)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = false
                mediaPlayer?.seekTo(seekBar?.progress ?: 0)
            }
        })

        binding.btnRewind5s.setOnClickListener {
            val mp = mediaPlayer ?: return@setOnClickListener
            val target = (mp.currentPosition - 5000).coerceAtLeast(0)
            mp.seekTo(target)
            binding.seekBarPlayer.progress = target
            binding.tvPlayerCurrentTime.text = formatMillis(target)
        }

        binding.btnForward5s.setOnClickListener {
            val mp = mediaPlayer ?: return@setOnClickListener
            val target = (mp.currentPosition + 5000).coerceAtMost(mp.duration)
            mp.seekTo(target)
            binding.seekBarPlayer.progress = target
            binding.tvPlayerCurrentTime.text = formatMillis(target)
        }

        binding.btnPlayerPlayPause.setOnClickListener {
            val mp = mediaPlayer ?: return@setOnClickListener
            if (mp.isPlaying) {
                mp.pause()
                binding.btnPlayerPlayPause.text = "Play"
            } else {
                mp.start()
                binding.btnPlayerPlayPause.text = "Pause"
            }
            adapter.notifyDataSetChanged()
        }

        binding.btnClosePlayer.setOnClickListener {
            stopPlayback()
        }

        binding.actionRename.setOnClickListener {
            val file = selectedFiles.firstOrNull() ?: return@setOnClickListener
            showRenameDialog(file)
        }

        binding.actionExport.setOnClickListener {
            if (selectedFiles.isEmpty()) return@setOnClickListener
            var successCount = 0
            for (file in selectedFiles) {
                if (recordingManager.exportToGallery(file)) successCount++
            }
            Toast.makeText(
                this,
                "$successCount file(s) saved to Music/MicToSpeakerPro!",
                Toast.LENGTH_LONG
            ).show()
            selectedFiles.clear()
            adapter.notifyDataSetChanged()
            updateSelectionUi()
        }

        binding.actionShare.setOnClickListener {
            val file = selectedFiles.firstOrNull() ?: return@setOnClickListener
            recordingManager.shareRecording(file)
        }

        binding.actionDelete.setOnClickListener {
            if (selectedFiles.isEmpty()) return@setOnClickListener
            MaterialAlertDialogBuilder(this)
                .setTitle("Delete ${selectedFiles.size} recording(s)?")
                .setMessage("This will permanently remove the selected files from the app.")
                .setPositiveButton("Delete") { _, _ ->
                    if (currentlyPlayingFile in selectedFiles) stopPlayback()
                    selectedFiles.forEach { it.delete() }
                    selectedFiles.clear()
                    loadRecordings(binding.etSearch.text.toString())
                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun togglePlay(file: File) {
        if (currentlyPlayingFile == file && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                binding.btnPlayerPlayPause.text = "Play"
            } else {
                mp.start()
                binding.btnPlayerPlayPause.text = "Pause"
            }
            adapter.notifyDataSetChanged()
            return
        }

        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
                setOnCompletionListener {
                    binding.btnPlayerPlayPause.text = "Play"
                    binding.seekBarPlayer.progress = 0
                    binding.tvPlayerCurrentTime.text = "00:00"
                    adapter.notifyDataSetChanged()
                }
            }
            mediaPlayer = mp
            currentlyPlayingFile = file

            binding.cardAudioPlayer.visibility = View.VISIBLE
            binding.tvNowPlayingTitle.text = file.nameWithoutExtension
            binding.seekBarPlayer.max = mp.duration.coerceAtLeast(1)
            binding.seekBarPlayer.progress = 0
            binding.tvPlayerCurrentTime.text = "00:00"
            binding.tvPlayerTotalTime.text = formatMillis(mp.duration)
            binding.btnPlayerPlayPause.text = "Pause"

            seekHandler.removeCallbacks(seekRunnable)
            seekHandler.post(seekRunnable)
            adapter.notifyDataSetChanged()
        } catch (e: Exception) {
            Toast.makeText(this, "Playback error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopPlayback() {
        seekHandler.removeCallbacks(seekRunnable)
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        currentlyPlayingFile = null
        binding.cardAudioPlayer.visibility = View.GONE
        adapter.notifyDataSetChanged()
    }

    private fun formatMillis(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }

    private fun showRenameDialog(file: File) {
        val editText = EditText(this).apply {
            setText(file.nameWithoutExtension)
            setSelection(text.length)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Rename Recording")
            .setView(editText)
            .setPositiveButton("Save") { _, _ ->
                val newName = editText.text.toString()
                if (recordingManager.renameRecording(file, newName)) {
                    selectedFiles.clear()
                    loadRecordings(binding.etSearch.text.toString())
                    Toast.makeText(this, "Renamed!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Invalid or duplicate name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopPlayback()
    }

    inner class RecordingsAdapter : RecyclerView.Adapter<RecordingsAdapter.ViewHolder>() {

        var items: List<File> = emptyList()
            private set

        private val dateFmt = SimpleDateFormat("dd/MM/yy • hh:mm a", Locale.getDefault())

        fun submitList(newItems: List<File>) {
            items = newItems
            notifyDataSetChanged()
        }

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val cardItem: MaterialCardView = view.findViewById(R.id.cardItem)
            val btnPlayPause: TextView = view.findViewById(R.id.btnPlayPause)
            val tvFileName: TextView = view.findViewById(R.id.tvFileName)
            val tvDurationChip: TextView = view.findViewById(R.id.tvDurationChip)
            val tvFileMeta: TextView = view.findViewById(R.id.tvFileMeta)
            val cbSelect: CheckBox = view.findViewById(R.id.cbSelect)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_recording, parent, false)
            return ViewHolder(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val file = items[position]
            val isSelected = selectedFiles.contains(file)
            val isActivelyPlaying = currentlyPlayingFile == file && (mediaPlayer?.isPlaying == true)

            holder.tvFileName.text = file.nameWithoutExtension

            val audioBytes = (file.length() - 44).coerceAtLeast(0)
            val totalSeconds = (audioBytes / 96000).toInt()
            val mins = totalSeconds / 60
            val secs = totalSeconds % 60
            holder.tvDurationChip.text = String.format(Locale.getDefault(), "%02d:%02d", mins, secs)

            val dateStr = dateFmt.format(Date(file.lastModified()))
            val sizeKb = file.length() / 1024
            holder.tvFileMeta.text = "$dateStr  •  ${sizeKb} KB"
            holder.btnPlayPause.text = if (isActivelyPlaying) "⏸" else "▶"

            holder.cbSelect.setOnCheckedChangeListener(null)
            holder.cbSelect.isChecked = isSelected

            val strokeColor = if (isSelected || currentlyPlayingFile == file) {
                ContextCompat.getColor(this@RecordingsActivity, R.color.orange_primary)
            } else {
                ContextCompat.getColor(this@RecordingsActivity, R.color.card_stroke)
            }
            holder.cardItem.strokeColor = strokeColor

            holder.btnPlayPause.setOnClickListener {
                togglePlay(file)
            }

            val toggleSelect = {
                if (selectedFiles.contains(file)) {
                    selectedFiles.remove(file)
                } else {
                    selectedFiles.add(file)
                }
                notifyItemChanged(position)
                updateSelectionUi()
            }

            holder.cbSelect.setOnClickListener { toggleSelect() }
            holder.cardItem.setOnClickListener { toggleSelect() }
        }
    }
}
