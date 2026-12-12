package com.aira.assistant.automation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Runs phone commands using ordinary Android intents and public APIs only.
 * It never sends messages or places calls by itself: it opens the dialer or
 * WhatsApp ready to go, and the user presses the final button.
 */
class AutomationExecutor(private val context: Context) {

    sealed interface Result {
        data class Done(val message: String) : Result
        data class NeedPermission(val permission: String) : Result
        data class Failed(val message: String) : Result
    }

    fun execute(cmd: Command): Result = when (cmd) {
        is Command.OpenApp -> openApp(cmd.app)
        Command.OpenSettings -> launch(Intent(Settings.ACTION_SETTINGS), "Opening Settings.")
        Command.OpenCamera -> launch(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Opening the camera.")
        Command.OpenPhone -> launch(Intent(Intent.ACTION_DIAL), "Opening the phone.")
        is Command.Flashlight -> flashlight(cmd.on)
        Command.DateTime -> dateTime()
        is Command.Timer -> timer(cmd)
        is Command.Alarm -> alarm(cmd)
        is Command.Navigate -> navigate(cmd.place)
        is Command.Call -> call(cmd.target)
        is Command.WhatsAppMessage -> whatsApp(cmd)
        is Command.Media -> media(cmd.action)
        is Command.Remember -> Result.Failed("Memory commands are handled elsewhere.")
    }

    // ---- apps and screens -------------------------------------------------

    private fun openApp(app: AppTarget): Result {
        val pm = context.packageManager
        val intent = app.packages.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
            ?: return Result.Failed("${app.label} doesn't seem to be installed.")
        return launch(intent, "Opening ${app.label}.")
    }

    private fun launch(intent: Intent, doneMessage: String): Result = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        Result.Done(doneMessage)
    } catch (e: ActivityNotFoundException) {
        Result.Failed("I couldn't find an app to do that.")
    } catch (e: SecurityException) {
        Result.Failed("Android didn't allow that action.")
    }

    // ---- flashlight -------------------------------------------------------

    private fun flashlight(on: Boolean): Result {
        return try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cm.cameraIdList.firstOrNull {
                val c = cm.getCameraCharacteristics(it)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: return Result.Failed("This phone has no flashlight I can use.")
            cm.setTorchMode(id, on)
            Result.Done(if (on) "Flashlight on." else "Flashlight off.")
        } catch (e: Exception) {
            Result.Failed("I couldn't control the flashlight right now.")
        }
    }

    // ---- date / time ------------------------------------------------------

    private fun dateTime(): Result {
        val now = Date()
        val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(now)
        val date = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(now)
        return Result.Done("It's $time on $date.")
    }

    // ---- reminders --------------------------------------------------------

    private fun timer(cmd: Command.Timer): Result {
        val i = Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, cmd.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, cmd.message)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val mins = cmd.seconds / 60
        val spoken = if (cmd.seconds < 60) "${cmd.seconds} seconds" else if (mins < 60) "$mins minutes" else "${mins / 60} hours"
        return launch(i, "Okay, timer set for $spoken.")
    }

    private fun alarm(cmd: Command.Alarm): Result {
        val i = Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, cmd.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, cmd.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, cmd.message)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        val label = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(
            java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, cmd.hour)
                set(java.util.Calendar.MINUTE, cmd.minute)
            }.time
        )
        return launch(i, "Okay, alarm set for $label.")
    }

    // ---- navigation -------------------------------------------------------

    private fun navigate(place: String): Result {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(place)))
        val first = launch(nav, "Starting navigation to $place.")
        if (first is Result.Done) return first
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)))
        return launch(geo, "Showing $place on the map.")
    }

    // ---- call and WhatsApp (confirmed by the caller before reaching here) --

    private sealed interface Resolved {
        data class Found(val digits: String) : Resolved
        data object NeedPermission : Resolved
        data object NotFound : Resolved
    }

    private fun resolveNumber(target: String): Resolved {
        val digitsOnly = target.filter { it.isDigit() }
        if (digitsOnly.length >= 6 && target.all { it.isDigit() || it in "+ -()" }) {
            return Resolved.Found(target.filter { it.isDigit() || it == '+' })
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return Resolved.NeedPermission

        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$target%"),
            null
        ) ?: return Resolved.NotFound
        cursor.use {
            return if (it.moveToFirst()) Resolved.Found(it.getString(0).filter { c -> c.isDigit() || c == '+' })
            else Resolved.NotFound
        }
    }

    private fun call(target: String): Result = when (val n = resolveNumber(target)) {
        Resolved.NeedPermission -> Result.NeedPermission(Manifest.permission.READ_CONTACTS)
        Resolved.NotFound -> Result.Failed("I couldn't find \"$target\" in your contacts. You can say the phone number instead.")
        is Resolved.Found -> launch(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n.digits))),
            "Opening the dialer for $target. Press call to dial."
        )
    }

    private fun whatsApp(cmd: Command.WhatsAppMessage): Result = when (val n = resolveNumber(cmd.target)) {
        Resolved.NeedPermission -> Result.NeedPermission(Manifest.permission.READ_CONTACTS)
        Resolved.NotFound -> Result.Failed("I couldn't find \"${cmd.target}\" in your contacts. You can say the phone number instead.")
        is Resolved.Found -> {
            var digits = n.digits.removePrefix("+")
            if (digits.length == 10) digits = "91$digits" // assume India when no country code
            val text = cmd.body?.let { "?text=" + Uri.encode(it) }.orEmpty()
            val uri = Uri.parse("https://wa.me/$digits$text")
            val viaApp = Intent(Intent.ACTION_VIEW, uri).setPackage("com.whatsapp")
            val r = launch(viaApp, "WhatsApp is ready. Press send when you're happy with it.")
            if (r is Result.Done) r else launch(Intent(Intent.ACTION_VIEW, uri), "Opening the chat. Press send when ready.")
        }
    }

    // ---- media ------------------------------------------------------------

    private fun media(action: MediaAction): Result {
        val code = when (action) {
            MediaAction.Play -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaAction.Pause -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaAction.Next -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaAction.Previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return Result.Done(
            when (action) {
                MediaAction.Play -> "Playing."
                MediaAction.Pause -> "Paused."
                MediaAction.Next -> "Next track."
                MediaAction.Previous -> "Previous track."
            }
        )
    }
}
