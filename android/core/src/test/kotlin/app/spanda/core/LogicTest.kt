package app.spanda.core

import app.spanda.core.character.Activity
import app.spanda.core.character.CharacterBrain
import app.spanda.core.character.Pose
import app.spanda.core.character.Surroundings
import app.spanda.core.input.ShakeDetector
import app.spanda.core.input.TapCounter
import app.spanda.core.math.Calculator
import app.spanda.core.math.UnitConverter
import app.spanda.core.safety.SafetyPolicy
import app.spanda.core.screen.ScreenNode
import app.spanda.core.screen.SelectorMatcher
import app.spanda.core.text.FuzzyMatcher
import app.spanda.core.text.MatchResult
import app.spanda.core.text.Text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private val apps = listOf("YouTube", "YouTube Music", "WhatsApp", "Camera", "Chrome", "Settings", "Maps", "Messenger", "Messages")

    private fun app(name: String) = FuzzyMatcher.best(name, apps) { it }

    @Test fun appNames() {
        assertEquals(MatchResult.Found("YouTube"), app("youtube"))
        assertEquals(MatchResult.Found("YouTube Music"), app("youtube music"))
        assertEquals(MatchResult.Found("WhatsApp"), app("whats app"))
        assertEquals(MatchResult.Found("WhatsApp"), app("व्हाट्सएप"))
        assertEquals(MatchResult.Found("Camera"), app("क्यामेरा"))
        assertEquals(MatchResult.NotFound, app("zzzz"))
    }

    @Test fun contactNames() {
        val people = listOf("Alex Smith", "Alex Brown", "Sita Sharma", "Ram Thapa")
        val alex = FuzzyMatcher.best("Alex", people) { it }
        assertTrue(alex is MatchResult.Ambiguous)
        assertEquals(MatchResult.Found("Sita Sharma"), FuzzyMatcher.best("सीता", people) { it })
        assertEquals(MatchResult.Found("Ram Thapa"), FuzzyMatcher.best("राम थापा", people) { it })
    }

    @Test fun transliteration() {
        assertEquals("ram", Text.transliterate("राम"))
        assertEquals("sita", Text.transliterate("सीता"))
        assertEquals("123", Text.latinDigits("१२३"))
    }

    @Test fun calculator() {
        assertEquals(120.0, Calculator.evaluate("15 percent of 800")!!, 1e-9)
        assertEquals(14.0, Calculator.evaluate("2 plus 3 times 4")!!, 1e-9)
        assertEquals(20.0, Calculator.evaluate("(2+3)x4")!!, 1e-9)
        assertEquals("0.333333", Calculator.format(Calculator.evaluate("1 ÷ 3")!!))
        assertNull(Calculator.evaluate("1/0"))
        assertNull(Calculator.evaluate("42"))
        assertNull(Calculator.evaluate("hello+1"))
        assertNull(Calculator.evaluate("(".repeat(150) + "1+1"))
    }

    @Test fun units() {
        assertEquals(6.213712, UnitConverter.convert(10.0, "km", "miles")!!.value, 1e-5)
        assertEquals(212.0, UnitConverter.convert(100.0, "celsius", "fahrenheit")!!.value, 1e-9)
        assertEquals(11.6638038, UnitConverter.convert(1.0, "tola", "grams")!!.value, 1e-6)
        assertNull(UnitConverter.convert(1.0, "km", "kg"))
    }

    @Test fun bankingAndPaymentAppsAreBlocked() {
        listOf(
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "com.f1soft.esewa", "com.khalti",
            "com.example.mbank", "np.com.nabilbank.app", "com.company.wallet",
        ).forEach { assertTrue(it, SafetyPolicy.isBlockedApp(it)) }
        assertTrue(SafetyPolicy.isBlockedApp("com.x.y", "Global IME Mobile Banking"))
        assertTrue(SafetyPolicy.isBlockedApp("com.x.y", "Samsung Pay"))
        listOf("com.whatsapp", "com.google.android.youtube", "com.android.vending", "com.android.chrome").forEach {
            assertFalse(it, SafetyPolicy.isBlockedApp(it))
        }
        assertFalse(SafetyPolicy.isBlockedApp("com.x.player", "Player Display"))
    }

    @Test fun sensitiveFieldsAndRedaction() {
        assertTrue(SafetyPolicy.isSensitiveField(true))
        assertTrue(SafetyPolicy.isSensitiveField(false, "Enter OTP"))
        assertTrue(SafetyPolicy.isSensitiveField(false, null, "com.app:id/card_number"))
        assertTrue(SafetyPolicy.isSensitiveField(false, "4-digit PIN"))
        assertFalse(SafetyPolicy.isSensitiveField(false, "Search", "Type a message", "pinned chats"))
        assertEquals("Your OTP is [code hidden]. Do not share.", SafetyPolicy.redact("Your OTP is 482913. Do not share."))
        assertFalse(SafetyPolicy.redact("G-123456 is your verification code").contains("123456"))
        assertFalse(SafetyPolicy.redact("Card 4111 1111 1111 1111 charged").contains("4111"))
        assertFalse(SafetyPolicy.redact("password: hunter2").contains("hunter2"))
        assertEquals("Meet at 1830 near gate 4", SafetyPolicy.redact("Meet at 1830 near gate 4"))
    }

    @Test fun riskyTapsNeedConfirmation() {
        listOf("Send", "Delete chat", "Pay now", "Uninstall", "Buy", "भेजें", "पठाउनुहोस्").forEach {
            assertTrue(it, SafetyPolicy.isRiskyTap(it))
        }
        listOf("Search", "Next", "Settings", "Display", "Sender name").forEach { assertFalse(it, SafetyPolicy.isRiskyTap(it)) }
    }

    @Test fun permissionAndInstallerScreensAreProtected() {
        listOf(
            "com.lbe.security.miui", "com.miui.securitycenter", "com.miui.packageinstaller",
            "com.google.android.permissioncontroller", "com.android.packageinstaller",
        ).forEach { assertTrue(it, SafetyPolicy.isProtectedSystemScreen(it)) }
        listOf("com.whatsapp", "com.android.settings", "com.google.android.youtube")
            .forEach { assertFalse(it, SafetyPolicy.isProtectedSystemScreen(it)) }
    }

    @Test fun acceptingAQuestionNeedsConfirmation() {
        listOf("Yes", "OK", "Allow", "Accept", "I agree", "Continue", "Clear all", "Reply", "डिलीट", "send button")
            .forEach { assertTrue(it, SafetyPolicy.isRiskyTap(it)) }
        listOf("Books", "Looking", "Facebook", "Library", "Okra recipes")
            .forEach { assertFalse(it, SafetyPolicy.isRiskyTap(it)) }
    }

    @Test fun selectors() {
        val nodes = listOf(
            ScreenNode(0, "Search", "", "", false),
            ScreenNode(1, "", "Send", "com.app:id/send", true),
            ScreenNode(2, "Account settings", "", "", true),
        )
        assertEquals(1, SelectorMatcher.find("send", nodes)?.index)
        assertEquals(1, SelectorMatcher.find("भेजें", nodes)?.index)
        assertEquals(2, SelectorMatcher.find("account setting", nodes)?.index)
        assertNull(SelectorMatcher.find("logout", nodes))
    }

    @Test fun sleepsOfflineWakesForTasksAndDozesAgain() {
        val brain = CharacterBrain(startOnline = true)
        assertEquals(Pose.IDLE, brain.pose(1_000))
        brain.update(Surroundings(online = false), 2_000)
        assertEquals(Pose.SLEEPING, brain.pose(2_001))
        brain.interact(3_000)
        assertEquals(Pose.WAKING, brain.pose(3_100))
        brain.setActivity(Activity.LISTENING, 4_000)
        assertEquals(Pose.LISTENING, brain.pose(100_000))
        brain.setActivity(Activity.NONE, 100_000)
        assertEquals(Pose.IDLE, brain.pose(100_000 + CharacterBrain.STAY_AWAKE_MS - 1))
        assertEquals(Pose.SLEEPING, brain.pose(100_000 + CharacterBrain.STAY_AWAKE_MS))
        brain.update(Surroundings(online = true), 200_000)
        assertEquals(Pose.BACK_ONLINE, brain.pose(200_100))
        assertEquals(Pose.IDLE, brain.pose(200_000 + CharacterBrain.BACK_ONLINE_MS))
    }

    @Test fun moodsFollowThePhone() {
        val brain = CharacterBrain()
        brain.update(Surroundings(charging = true, batteryPercent = 50), 0)
        assertEquals(Pose.CHARGING, brain.pose(1))
        brain.update(Surroundings(batteryPercent = 10), 0)
        assertEquals(Pose.SAD, brain.pose(1))
        brain.update(Surroundings(batteryTemperatureC = 45f), 0)
        assertEquals(Pose.HOT, brain.pose(1))
        brain.update(Surroundings(musicPlaying = true), 0)
        assertEquals(Pose.DANCING, brain.pose(1))
        brain.sleepNow()
        assertEquals(Pose.SLEEPING, brain.pose(2))
    }

    @Test fun tapsAndShake() {
        val taps = TapCounter()
        assertNull(taps.tap(1_000))
        assertNull(taps.flush(1_100))
        assertEquals(1, taps.flush(1_400))
        taps.tap(2_000); taps.tap(2_200)
        assertEquals(2, taps.flush(2_600))
        taps.tap(3_000); taps.tap(3_150)
        assertEquals(3, taps.tap(3_300))
        assertNull(taps.flush(4_000))

        val shake = ShakeDetector()
        assertFalse(shake.sample(0f, 9.8f, 0f, 0))
        assertFalse(shake.sample(30f, 0f, 0f, 100))
        assertFalse(shake.sample(-30f, 0f, 0f, 300))
        assertTrue(shake.sample(30f, 0f, 0f, 500))
    }
}
