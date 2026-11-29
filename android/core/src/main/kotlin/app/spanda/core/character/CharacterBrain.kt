package app.spanda.core.character

enum class Activity { NONE, LISTENING, THINKING, SPEAKING, WORKING }

enum class Mood { HAPPY, CONFUSED }

data class Surroundings(
    val online: Boolean = true,
    val charging: Boolean = false,
    val batteryPercent: Int = 100,
    val batteryTemperatureC: Float = 25f,
    val musicPlaying: Boolean = false,
    val screenOn: Boolean = true,
)

/** The pose to draw. [id] matches a state name in the character art. */
enum class Pose(val id: String) {
    IDLE("idle"), LISTENING("listening"), THINKING("thinking"), SPEAKING("speaking"), WORKING("working"),
    HAPPY("happy"), CONFUSED("confused"), SAD("sad"), SLEEPING("sleeping"), WAKING("waking"),
    BACK_ONLINE("back_online"), CHARGING("charging"), HOT("hot"), DANCING("dancing"),
}

/**
 * Decides what the character is doing. Pure logic: the caller passes the current time,
 * so every rule can be unit tested.
 *
 * Offline the character sleeps. Talking to it wakes it; it dozes off again after
 * [STAY_AWAKE_MS]. When the internet returns it plays a short "back online" pose.
 */
class CharacterBrain(startOnline: Boolean = true) {
    var surroundings = Surroundings(online = startOnline)
        private set
    private var activity = Activity.NONE
    private var awakeUntil = 0L
    private var wakingUntil = 0L
    private var backOnlineUntil = 0L
    private var mood: Mood? = null
    private var moodUntil = 0L
    private var asleepByRequest = false

    fun update(new: Surroundings, now: Long) {
        val old = surroundings
        surroundings = new
        if (!old.online && new.online) {
            backOnlineUntil = now + BACK_ONLINE_MS
            asleepByRequest = false
        }
        if (old.online && !new.online) {
            backOnlineUntil = 0
            awakeUntil = 0
        }
    }

    fun setActivity(new: Activity, now: Long) {
        if (new != Activity.NONE) interact(now)
        if (activity != Activity.NONE && new == Activity.NONE) awakeUntil = now + STAY_AWAKE_MS
        activity = new
    }

    /** The user touched or spoke to the character. */
    fun interact(now: Long) {
        if (isAsleep(now)) wakingUntil = now + WAKING_MS
        asleepByRequest = false
        awakeUntil = now + STAY_AWAKE_MS
    }

    fun react(new: Mood, now: Long) {
        mood = new
        moodUntil = now + MOOD_MS
    }

    fun sleepNow() {
        asleepByRequest = true
        activity = Activity.NONE
        awakeUntil = 0
        wakingUntil = 0
        moodUntil = 0
    }

    private fun isAsleep(now: Long): Boolean =
        activity == Activity.NONE && now >= awakeUntil && (asleepByRequest || !surroundings.online)

    fun pose(now: Long): Pose {
        if (now < wakingUntil) return Pose.WAKING
        when (activity) {
            Activity.LISTENING -> return Pose.LISTENING
            Activity.THINKING -> return Pose.THINKING
            Activity.SPEAKING -> return Pose.SPEAKING
            Activity.WORKING -> return Pose.WORKING
            Activity.NONE -> Unit
        }
        val currentMood = mood
        if (currentMood != null && now < moodUntil) {
            return if (currentMood == Mood.HAPPY) Pose.HAPPY else Pose.CONFUSED
        }
        if (isAsleep(now)) return Pose.SLEEPING
        if (now < backOnlineUntil) return Pose.BACK_ONLINE
        val s = surroundings
        return when {
            s.batteryTemperatureC >= HOT_C -> Pose.HOT
            s.batteryPercent <= LOW_BATTERY && !s.charging -> Pose.SAD
            s.charging && s.batteryPercent < 100 -> Pose.CHARGING
            s.musicPlaying -> Pose.DANCING
            else -> Pose.IDLE
        }
    }

    companion object {
        const val STAY_AWAKE_MS = 20_000L
        const val WAKING_MS = 900L
        const val BACK_ONLINE_MS = 4_000L
        const val MOOD_MS = 2_500L
        const val HOT_C = 43f
        const val LOW_BATTERY = 15
    }
}
