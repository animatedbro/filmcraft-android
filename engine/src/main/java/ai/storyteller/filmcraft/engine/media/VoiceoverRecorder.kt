package ai.storyteller.filmcraft.engine.media

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VoiceoverRecorder @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val voDir = File(context.filesDir, "voiceovers").apply { mkdirs() }
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    fun startRecording(): Boolean {
        stopRecording()
        val outFile = File(voDir, "vo_${UUID.randomUUID()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(48000)
                setAudioEncodingBitRate(128000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            currentFile = outFile
            true
        } catch (_: Exception) {
            runCatching { rec.release() }
            outFile.delete()
            false
        }
    }

    fun stopRecording(): Uri? {
        val file = currentFile
        val rec = recorder
        recorder = null
        currentFile = null
        if (rec == null || file == null) return null
        return try {
            rec.stop()
            rec.release()
            if (file.exists() && file.length() > 0L) Uri.fromFile(file) else null
        } catch (_: Exception) {
            runCatching { rec.release() }
            file.delete()
            null
        }
    }
}
