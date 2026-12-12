package com.aira.assistant

import com.aira.assistant.ai.AiClient
import com.aira.assistant.ai.DetectedLanguage
import com.aira.assistant.ai.LanguageDetector
import com.aira.assistant.automation.AppTarget
import com.aira.assistant.automation.Command
import com.aira.assistant.automation.CommandParser
import com.aira.assistant.automation.MediaAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun p(s: String) = CommandParser.parse(s)

    @Test fun openApps() {
        assertEquals(Command.OpenApp(AppTarget.WhatsApp), p("Open WhatsApp"))
        assertEquals(Command.OpenApp(AppTarget.YouTube), p("open youtube"))
        assertEquals(Command.OpenApp(AppTarget.Instagram), p("launch Instagram"))
        assertEquals(Command.OpenSettings, p("open settings"))
        assertEquals(Command.OpenCamera, p("open the camera"))
        assertEquals(Command.OpenPhone, p("open phone"))
        assertEquals(Command.OpenApp(AppTarget.WhatsApp), p("వాట్సాప్ ఓపెన్ చెయ్యి"))
        assertEquals(Command.OpenApp(AppTarget.YouTube), p("यूट्यूब खोलो"))
        assertEquals(Command.OpenCamera, p("కెమెరా ఓపెన్ చేయి"))
    }

    @Test fun flashlight() {
        assertEquals(Command.Flashlight(true), p("turn on the flashlight"))
        assertEquals(Command.Flashlight(false), p("turn off torch"))
        assertEquals(Command.Flashlight(false), p("टॉर्च बंद करो"))
    }

    @Test fun dateTime() {
        assertEquals(Command.DateTime, p("what time is it?"))
        assertEquals(Command.DateTime, p("What's the date today"))
        assertEquals(Command.DateTime, p("अभी कितने बजे"))
    }

    @Test fun reminders() {
        assertEquals(Command.Timer(300, "drink water"), p("remind me to drink water in 5 minutes"))
        assertEquals(Command.Timer(600, "AIRA timer"), p("set a timer for 10 minutes"))
        assertEquals(Command.Alarm(6, 30, "AIRA alarm"), p("set an alarm for 6:30 am"))
        assertEquals(Command.Alarm(19, 0, "call mom"), p("remind me to call mom at 7 pm"))
        assertNull(p("set an alarm for 13 pm"))
    }

    @Test fun navigationCallsMessages() {
        assertEquals(Command.Navigate("Hyderabad airport"), p("navigate to Hyderabad airport"))
        assertEquals(Command.Call("mom"), p("call mom"))
        assertEquals(Command.Call("అమ్మ"), p("అమ్మకి కాల్ చేయి"))
        assertEquals(Command.Call("मम्मी"), p("मम्मी को कॉल करो"))
        assertEquals(Command.WhatsAppMessage("Ravi", "I will be late"), p("send a message to Ravi saying I will be late"))
        assertEquals(Command.WhatsAppMessage("Ravi", null), p("send whatsapp message to Ravi"))
        assertTrue(p("call mom")!!.needsConfirmation)
        assertTrue(!p("open youtube")!!.needsConfirmation)
    }

    @Test fun media() {
        assertEquals(Command.Media(MediaAction.Pause), p("pause the music"))
        assertEquals(Command.Media(MediaAction.Next), p("next song"))
        assertEquals(Command.Media(MediaAction.Previous), p("previous song"))
    }

    @Test fun remember() {
        assertEquals(Command.Remember("my sister's name is Lakshmi"), p("Remember that my sister's name is Lakshmi"))
        assertEquals(Command.Remember("నా పేరు రవి"), p("నా పేరు రవి గుర్తుంచుకో"))
    }

    @Test fun notCommands() {
        assertNull(p("explain photosynthesis"))
        assertNull(p("who is the prime minister of India"))
        assertNull(p("ప్రపంచంలో ఎత్తైన పర్వతం ఏది"))
    }

    @Test fun language() {
        assertEquals(DetectedLanguage.English, LanguageDetector.detect("hello there"))
        assertEquals(DetectedLanguage.Telugu, LanguageDetector.detect("నమస్కారం ఎలా ఉన్నారు"))
        assertEquals(DetectedLanguage.Hindi, LanguageDetector.detect("आप कैसे हैं"))
    }

    @Test fun turns() {
        val t = AiClient.toTurns(listOf("hi" to false, "a" to true, "b" to true, "ok" to false))
        assertEquals(listOf("user", "assistant"), t.map { it.role })
        assertEquals("a\nb", t[0].content)
    }
}
