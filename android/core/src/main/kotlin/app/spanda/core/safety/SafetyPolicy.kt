package app.spanda.core.safety

/**
 * Hard safety limits. They are enforced in code on the phone and cannot be switched
 * off by a voice command or by anything read from the screen.
 */
object SafetyPolicy {
    private val blockedPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", "com.google.android.apps.walletnfcrel", "com.phonepe.app",
        "net.one97.paytm", "in.org.npci.upiapp", "com.paypal.android.p2pmobile", "com.f1soft.esewa",
        "com.khalti", "com.swifttechnology.imepay", "com.venmo", "com.squareup.cash",
    )

    // Matched against whole parts of a package name or whole words of an app label.
    private val blockedWords = setOf(
        "bank", "banking", "mbank", "wallet", "pay", "payment", "payments", "esewa", "khalti", "paytm",
        "phonepe", "paypal", "imepay", "fonepay", "upi", "authenticator", "बैंक", "बैङ्क", "वॉलेट", "वालेट",
    )
    private val blockedFragments = listOf("bank", "wallet", "esewa", "khalti", "fonepay", "paytm", "phonepe", "authenticator")

    fun isBlockedApp(packageName: String, label: String = ""): Boolean {
        val name = packageName.lowercase()
        if (name in blockedPackages) return true
        if (name.split('.', '_').any { it in blockedWords }) return true
        if (blockedFragments.any { it in name }) return true
        val words = label.lowercase().split(' ', '-', '_').filter { it.isNotEmpty() }
        return words.any { word -> word in blockedWords || blockedFragments.any { it in word } }
    }

    // Xiaomi shows its own permission pop-ups and app controls from these.
    private val protectedPackages = setOf("com.lbe.security.miui", "com.miui.securitycenter", "com.miui.permcenter")

    /**
     * Screens that grant permissions or install apps. They may be opened by name, but
     * screen control never reads or taps them.
     */
    fun isProtectedSystemScreen(packageName: String): Boolean {
        val name = packageName.lowercase()
        return name in protectedPackages || name.endsWith("permissioncontroller") || name.endsWith("packageinstaller")
    }

    private val sensitiveHints = Regex(
        "pass ?word|passcode|\\bpin\\b|\\botp\\b|one[- ]time|verification code|security code|\\bcvv\\b|\\bcvc\\b|" +
            "card ?number|credit ?card|debit ?card|\\bmpin\\b|पासवर्ड|ओटीपी|पिन",
        RegexOption.IGNORE_CASE,
    )

    /** True for password, PIN, OTP and card fields. */
    fun isSensitiveField(isPassword: Boolean, vararg hints: CharSequence?): Boolean {
        if (isPassword) return true
        return hints.any { hint ->
            hint != null && sensitiveHints.containsMatchIn(hint.toString().replace('_', ' '))
        }
    }

    private val riskyTaps = Regex(
        "(?<![\\p{L}\\p{M}])(send|delete|remove|erase|pay|buy|purchase|order|checkout|transfer|uninstall|install|" +
            "reset|format|confirm|submit|post|share|publish|call|password|log ?out|sign ?out|block|report|" +
            "yes|ok|okay|allow|accept|agree|continue|proceed|clear|wipe|empty|discard|donate|subscribe|" +
            "unsubscribe|withdraw|recharge|top ?up|book|reply|forward|upload|deactivate|disable|leave|" +
            "हाँ|हां|हो|ठीक है|ठिक छ|डिलीट|डिलिट|" +
            "भेजें|भेजो|हटाएं|हटाओ|मिटाएं|भुगतान|खरीदें|पठाउनुहोस्|पठाऊ|मेटाउनुहोस्|तिर्नुहोस्|किन्नुहोस्)(?![\\p{L}\\p{M}])",
        RegexOption.IGNORE_CASE,
    )

    /** Tapping a button with one of these words could send, buy or delete, so a human must confirm. */
    fun isRiskyTap(label: String): Boolean = riskyTaps.containsMatchIn(label)

    private val cardNumber = Regex("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)")
    private val codeWords = Regex(
        "\\botp\\b|one[- ]time|verification|\\bcode\\b|passcode|\\bpin\\b|password|ओटीपी|कोड|पासवर्ड|पिन",
        RegexOption.IGNORE_CASE,
    )
    private val shortCode = Regex("(?<![\\d])(?:\\d[ -]?){3,9}\\d?(?![\\d])")
    private val passwordValue = Regex("((?:password|passcode|पासवर्ड)\\s*(?:is|:|=)\\s*)(\\S+)", RegexOption.IGNORE_CASE)

    /** Hides card numbers, one-time codes and passwords before text is shown or read aloud. */
    fun redact(text: String): String {
        var result = cardNumber.replace(text, "[card number hidden]")
        if (codeWords.containsMatchIn(result)) {
            result = passwordValue.replace(result) { it.groupValues[1] + "[hidden]" }
            result = shortCode.replace(result) { match ->
                if (match.value.count { it.isDigit() } >= 4) "[code hidden]" else match.value
            }
        }
        return result
    }
}
