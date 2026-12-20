package com.nudgepal.app.domain.companion

import com.example.R

enum class MessageCategory(val key: String) {
    GREETING("greeting"),
    SOFT_HEADS_UP("softHeadsUp"),
    LIMIT_REACHED("limitReached"),
    LONG_SESSION("longSession"),
    LATE_NIGHT("lateNight"),
    PRAISE("praise"),
    COMEBACK("comeback"),
    WEEKLY_REPORT("weeklyReport"),
    REFLECTIVE_QUESTION("reflectiveQuestion"),
    REPLACEMENT_SUGGESTION("replacementSuggestion"),
    MEDICATION_REMINDER("medicationReminder")
}

enum class TimeOfDayBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT
}

data class NudgeMessageVariant(
    val id: String,
    val template: String,
    val category: MessageCategory = MessageCategory.SOFT_HEADS_UP,
    val timeBucket: TimeOfDayBucket? = null
)

/**
 * Data-driven, offline companion message catalog (zero emojis in library text).
 * Contains at least 6 variants per category per personality (11 categories x 3 personalities = 198+ variants).
 * Strict language rules:
 * - No shame words ("addicted", "wasted", "failed", "lazy").
 * - No commands starting with "Stop" or "You must".
 * - Never claims to treat or cure addiction.
 * - Neutral, clear wording for medicationReminder.
 */
object CompanionMessages {

    val allPlaceholders: List<String> = listOf(
        "{nickname}",
        "{app}",
        "{minutesLeft}",
        "{streak}",
        "{why}",
        "{timeSaved}"
    )

    fun greetingRes(personality: CompanionPersonality): Int = when (personality) {
        CompanionPersonality.CHEERFUL_BUDDY -> R.string.home_greeting_cheerful
        CompanionPersonality.CALM_COACH -> R.string.home_greeting_calm
        CompanionPersonality.PLAYFUL_FRIEND -> R.string.home_greeting_playful
    }

    fun personalitySampleRes(personality: CompanionPersonality): Int = when (personality) {
        CompanionPersonality.CHEERFUL_BUDDY -> R.string.personality_cheerful_sample
        CompanionPersonality.CALM_COACH -> R.string.personality_calm_sample
        CompanionPersonality.PLAYFUL_FRIEND -> R.string.personality_playful_sample
    }

    fun personalityTitleRes(personality: CompanionPersonality): Int = when (personality) {
        CompanionPersonality.CHEERFUL_BUDDY -> R.string.personality_cheerful_title
        CompanionPersonality.CALM_COACH -> R.string.personality_calm_title
        CompanionPersonality.PLAYFUL_FRIEND -> R.string.personality_playful_title
    }

    fun whyChoiceLabelRes(choice: WhyChoice): Int = when (choice) {
        WhyChoice.RESTFUL_SLEEP -> R.string.why_sleep
        WhyChoice.FAMILY_FRIENDS -> R.string.why_family
        WhyChoice.PROJECTS_READING -> R.string.why_projects
        WhyChoice.PEACE_FOCUS -> R.string.why_focus
        WhyChoice.OTHER -> R.string.why_other
    }

    fun intensityTitleRes(intensity: NudgeIntensity): Int = when (intensity) {
        NudgeIntensity.CHILL -> R.string.intensity_chill_title
        NudgeIntensity.BALANCED -> R.string.intensity_balanced_title
        NudgeIntensity.FIRM -> R.string.intensity_firm_title
    }

    fun intensityDescRes(intensity: NudgeIntensity): Int = when (intensity) {
        NudgeIntensity.CHILL -> R.string.intensity_chill_desc
        NudgeIntensity.BALANCED -> R.string.intensity_balanced_desc
        NudgeIntensity.FIRM -> R.string.intensity_firm_desc
    }

    fun paceTitleRes(pace: TaperPace): Int = when (pace) {
        TaperPace.RELAXED -> R.string.plan_pace_relaxed
        TaperPace.STEADY -> R.string.plan_pace_steady
        TaperPace.AMBITIOUS -> R.string.plan_pace_ambitious
    }

    fun reminderTypeLabelRes(type: ReminderType): Int = when (type) {
        ReminderType.MEDICATION -> R.string.type_medication
        ReminderType.BREAK -> R.string.type_break
        ReminderType.HABIT -> R.string.type_habit
        ReminderType.TASK -> R.string.type_task
        ReminderType.WIND_DOWN -> R.string.type_wind_down
    }

    /**
     * Mood state machine:
     * - Sleepy: late night / quiet hours
     * - Celebrating: goal met (with usage data) or streak milestone (multiple of 5 or >= 3)
     * - Worried: > 90% of daily limit
     * - Happy: default steady state
     */
    fun moodForUsage(
        totalMinutes: Int,
        dailyGoalMinutes: Int,
        isQuietHours: Boolean,
        hasUsageData: Boolean,
        streakDays: Int = 0
    ): CompanionMood {
        if (isQuietHours) return CompanionMood.Sleepy
        if (!hasUsageData) {
            return if (streakDays >= 3 && streakDays % 5 == 0) CompanionMood.Celebrating else CompanionMood.Happy
        }
        val goal = dailyGoalMinutes.coerceAtLeast(30)
        val ratio = totalMinutes.toFloat() / goal.toFloat()
        return when {
            ratio > 0.90f -> CompanionMood.Worried
            ratio <= 0.55f || (streakDays > 0 && streakDays % 5 == 0) -> CompanionMood.Celebrating
            else -> CompanionMood.Happy
        }
    }

    fun medicationPlainMessage(title: String): String {
        val clean = title.trim().ifEmpty { "medication" }
        return "Time for your $clean."
    }

    val reflectiveQuestions: List<String> = listOf(
        "What are you hoping to find right now?",
        "How does your energy usually feel after scrolling this app?",
        "If you had an extra 20 minutes right now, what sounds nice?",
        "Is this a quick check-in, or is boredom nudging your thumb?",
        "What would feel good to finish before you wind down tonight?",
        "On a good day, how long do you like spending here?",
        "Would a sip of water or a quick stretch feel better first?"
    )

    fun pickReflectiveQuestion(previousIndex: Int, seed: Long): Pair<Int, String> {
        if (reflectiveQuestions.isEmpty()) return 0 to "What are you here for?"
        var index = ((seed and 0x7FFFFFFFL) % reflectiveQuestions.size).toInt()
        if (index == previousIndex) {
            index = (index + 1) % reflectiveQuestions.size
        }
        return index to reflectiveQuestions[index]
    }

    fun variantsFor(
        personality: CompanionPersonality,
        category: MessageCategory,
        timeBucket: TimeOfDayBucket? = null
    ): List<NudgeMessageVariant> {
        val all = catalog[personality to category].orEmpty()
        if (timeBucket == null) return all
        val matching = all.filter { it.timeBucket == null || it.timeBucket == timeBucket }
        return if (matching.size >= 2) matching else all
    }

    fun variantsFor(personality: CompanionPersonality, level: Int): List<NudgeMessageVariant> {
        val cat = when (level.coerceIn(1, 3)) {
            1 -> MessageCategory.SOFT_HEADS_UP
            2 -> MessageCategory.LIMIT_REACHED
            else -> MessageCategory.LONG_SESSION
        }
        return variantsFor(personality, cat)
    }

    fun allVariants(): List<NudgeMessageVariant> = catalog.values.flatten()

    fun format(
        variant: NudgeMessageVariant,
        nickname: String = "Chief",
        appName: String = "this app",
        minutesLeft: Int = 0,
        streakDays: Int = 0,
        whyText: String = "your goal",
        timeSaved: String = "0m"
    ): String {
        val safeNick = nickname.trim().ifEmpty { "friend" }
        val safeApp = appName.trim().ifEmpty { "this app" }
        val safeWhy = whyText.trim().ifEmpty { "your goal" }
        val safeSaved = timeSaved.trim().ifEmpty { "0m" }
        return variant.template
            .replace("{nickname}", safeNick)
            .replace("{app}", safeApp)
            .replace("{minutesLeft}", minutesLeft.coerceAtLeast(0).toString())
            .replace("{streak}", streakDays.coerceAtLeast(0).toString())
            .replace("{why}", safeWhy)
            .replace("{timeSaved}", safeSaved)
    }

    fun formatNudge(
        variant: NudgeMessageVariant,
        appName: String,
        nickname: String,
        remainingMin: Int,
        whyText: String,
        streakDays: Int = 0,
        timeSaved: String = "0m"
    ): String = format(
        variant = variant,
        nickname = nickname,
        appName = appName,
        minutesLeft = remainingMin,
        streakDays = streakDays,
        whyText = whyText,
        timeSaved = timeSaved
    )

    private fun build(
        prefix: String,
        category: MessageCategory,
        lines: List<String>,
        timeBuckets: List<TimeOfDayBucket?>? = null
    ): List<NudgeMessageVariant> = lines.mapIndexed { idx, text ->
        NudgeMessageVariant(
            id = "${prefix}_${category.key}_$idx",
            template = text,
            category = category,
            timeBucket = timeBuckets?.getOrNull(idx)
        )
    }

    private val greetingBuckets = listOf(
        TimeOfDayBucket.MORNING,
        TimeOfDayBucket.MORNING,
        TimeOfDayBucket.AFTERNOON,
        TimeOfDayBucket.AFTERNOON,
        TimeOfDayBucket.EVENING,
        TimeOfDayBucket.LATE_NIGHT
    )

    private val catalog: Map<Pair<CompanionPersonality, MessageCategory>, List<NudgeMessageVariant>> = mapOf(
        // ==================== CHEERFUL BUDDY ====================
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.GREETING) to build(
            "cb", MessageCategory.GREETING,
            listOf(
                "Good morning, {nickname}. How are you feeling about today?",
                "Morning check-in, {nickname}. Ready to give a bit of time to {why}?",
                "Hi {nickname}, how is your afternoon going so far?",
                "Hey {nickname}, nice to see you. Day {streak} is looking bright.",
                "Good evening, {nickname}. Winding down gently tonight?",
                "Still awake, {nickname}? How is your energy right now?"
            ),
            greetingBuckets
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.SOFT_HEADS_UP) to build(
            "cb", MessageCategory.SOFT_HEADS_UP,
            listOf(
                "Heads-up {nickname}, about {minutesLeft} min left on {app} today. You have got this.",
                "Nice pace on {app}. Around {minutesLeft} min left in your self-chosen plan.",
                "Friendly wave: {app} has {minutesLeft} min left before your mark for {why}.",
                "Checking in warmly, {nickname} — {minutesLeft} min left on {app}. Want to save some for later?",
                "You are riding a {streak}-day rhythm. {minutesLeft} min left on {app} today.",
                "Quick peek at {app}: {minutesLeft} min left in the budget you chose. Feeling good?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.LIMIT_REACHED) to build(
            "cb", MessageCategory.LIMIT_REACHED,
            listOf(
                "You hit the {app} goal you picked, {nickname}. Want 5 more min or call it a day?",
                "Right on your {app} mark. Ready to head back to {why}, or take 5 more?",
                "Goal reached on {app}. Your call — 5 more minutes, a quick pause, or all done?",
                "Nice awareness today, {nickname}. Wrap up {app} or grab 5 extra minutes?",
                "You have saved {timeSaved} so far. Want to close {app} here or add 5 min?",
                "That was your {app} target for today, {nickname}. How would you like to wrap up?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.LONG_SESSION) to build(
            "cb", MessageCategory.LONG_SESSION,
            listOf(
                "That was a long {app} stretch, {nickname}. Care for a quick breather?",
                "Hey {nickname}, popping back into {app} again? Want to stretch for a minute first?",
                "You are past your {app} plan — no guilt, just checking: ready for {why}?",
                "Long scroll on {app}? A 1-minute reset might feel surprisingly good.",
                "Checking in gently, {nickname}. Does {app} still feel helpful right now?",
                "Your {streak}-day wins still count. Ready to give {app} a friendly break?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.LATE_NIGHT) to build(
            "cb", MessageCategory.LATE_NIGHT,
            listOf(
                "It is getting late, {nickname}. Would tomorrow-you enjoy some quiet rest?",
                "Late-night check-in: ready to tuck {app} in and protect {why}?",
                "Soft glow reminder, {nickname}. Want to start winding down for sleep?",
                "Even small pauses help at night. Ready to set {app} down for a bit?",
                "Your eyes worked hard today, {nickname}. Want to call it a night?",
                "Still scrolling {app}? How is your sleepiness level right now?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.PRAISE) to build(
            "cb", MessageCategory.PRAISE,
            listOf(
                "You stayed under your goal, {nickname}. That was all you.",
                "Nice win today — {timeSaved} saved toward {why}.",
                "Day {streak} under your plan. Steady steps add up beautifully.",
                "Look at that progress on {app}, {nickname}. Proud of your consistency?",
                "Every mindful pause counts, and you earned today's win.",
                "Calm choices all day — {timeSaved} back for what matters to you."
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.COMEBACK) to build(
            "cb", MessageCategory.COMEBACK,
            listOf(
                "Tough day happens, {nickname}. Want a fresh start tomorrow?",
                "No judgment here — you are still ahead with {timeSaved} saved toward {why}.",
                "Rough stretch on {app}? Tomorrow is a wide open page.",
                "One busy day does not erase your {streak} wins. Ready to ease back in?",
                "How are you feeling after yesterday, {nickname}? Anything I can adjust?",
                "Steady progress has bumps. Want to try a gentler goal tomorrow?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.WEEKLY_REPORT) to build(
            "cb", MessageCategory.WEEKLY_REPORT,
            listOf(
                "This month you saved {timeSaved} for {why}. Want to check next week's goal, {nickname}?",
                "Weekly check-in: {timeSaved} saved and {streak} days steady. Your call on next week.",
                "Nice week, {nickname}. Ready to review a tiny step forward for {why}?",
                "You gave yourself {timeSaved} back recently. Keep last week's pace or nudge it down?",
                "Friendly Sunday summary: {timeSaved} saved. Want to peek at your taper plan?",
                "Progress looks warm this week, {nickname}. Want to accept your next gentle target?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.REFLECTIVE_QUESTION) to build(
            "cb", MessageCategory.REFLECTIVE_QUESTION,
            listOf(
                "What are you hoping to find on {app} right now, {nickname}?",
                "If you had an extra 20 minutes for {why}, what sounds fun?",
                "How does your energy usually feel after a visit to {app}?",
                "Is this a quick check-in, or is boredom nudging your thumb?",
                "What would make tonight feel calm and rewarding for you, {nickname}?",
                "On a great day, how much time feels just right on {app}?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.REPLACEMENT_SUGGESTION) to build(
            "cb", MessageCategory.REPLACEMENT_SUGGESTION,
            listOf(
                "How about a gentle 60-second shoulder stretch right now?",
                "Want to grab a cool glass of water before deciding?",
                "A breezy 2-minute walk across the room might feel great. Care to try?",
                "Want to take three slow breaths with me for a quick reset?",
                "Could be nice to text a friend you have been thinking about, {nickname}.",
                "Maybe stand up, roll your wrists, and look out a window for a minute?"
            )
        ),
        (CompanionPersonality.CHEERFUL_BUDDY to MessageCategory.MEDICATION_REMINDER) to build(
            "cb", MessageCategory.MEDICATION_REMINDER,
            listOf(
                "Time for your {app}.",
                "Scheduled reminder: {app}.",
                "Reminder to take {app}.",
                "It is time for {app}, {nickname}.",
                "Your scheduled {app} reminder is due now.",
                "Reminder: {app} is ready to mark done when completed."
            )
        ),

        // ==================== CALM COACH ====================
        (CompanionPersonality.CALM_COACH to MessageCategory.GREETING) to build(
            "cc", MessageCategory.GREETING,
            listOf(
                "Good morning, {nickname}. What matters most as your day begins?",
                "Quiet morning welcome, {nickname}. How is your mind feeling?",
                "Good afternoon, {nickname}. Taking a steady breath before diving in?",
                "Welcome back, {nickname}. Carrying {streak} calm days forward.",
                "Good evening, {nickname}. How would you like the rest of tonight to feel?",
                "Late hour check-in, {nickname}. Checking in gently — all okay?"
            ),
            greetingBuckets
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.SOFT_HEADS_UP) to build(
            "cc", MessageCategory.SOFT_HEADS_UP,
            listOf(
                "Gentle note: about {minutesLeft} min remaining in your {app} plan today.",
                "Quiet check-in, {nickname}. You have {minutesLeft} min left in your {app} budget.",
                "Noticing your {app} time calmly — {minutesLeft} min left for today's goal.",
                "A little space left on {app}. Keeping room open for {why}?",
                "Steady pace, {nickname}. {minutesLeft} min remaining in the {app} time you chose.",
                "Pause for a heartbeat: {minutesLeft} min left on {app}. Still serving you?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.LIMIT_REACHED) to build(
            "cc", MessageCategory.LIMIT_REACHED,
            listOf(
                "You have reached the {app} limit you set. Want 5 more minutes or to step away?",
                "Pause point on {app}, {nickname}. How are you feeling about wrapping up?",
                "Right at your chosen mark on {app}. Return to {why}, or add 5 minutes?",
                "Your {app} budget is complete for now. What feels right next?",
                "You have reclaimed {timeSaved} so far. Ready to rest {app} here?",
                "A natural stopping point on {app}, {nickname}. Choose gently what comes next."
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.LONG_SESSION) to build(
            "cc", MessageCategory.LONG_SESSION,
            listOf(
                "Long session on {app}. How is your energy right now, {nickname}?",
                "You are over today's {app} goal. Want to take a slow breath before continuing?",
                "Gentle pause: what are you hoping to find in {app} right now?",
                "No rush, no judgment. Would a brief break from {app} help you reset?",
                "Noticing tension or ease during this {app} visit, {nickname}?",
                "Even mid-session, you can choose a pause. Care for one quiet minute?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.LATE_NIGHT) to build(
            "cc", MessageCategory.LATE_NIGHT,
            listOf(
                "It is late, {nickname}. Would resting the screen support {why}?",
                "Quiet night reminder: tomorrow morning may feel lighter with sleep.",
                "Noticing the hour on {app}. Ready to wind down gently?",
                "Your body might appreciate softer light soon, {nickname}.",
                "If you are still awake, a calm breath can ease the transition to rest.",
                "Is {app} bringing peace right now, or would rest feel kinder?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.PRAISE) to build(
            "cc", MessageCategory.PRAISE,
            listOf(
                "Steady choices today, {nickname}. You honored your goal.",
                "You reclaimed {timeSaved} for {why}. That quiet effort was yours.",
                "Day {streak} aligned with your plan. Notice how that feels.",
                "Thoughtful pacing on {app} today, {nickname}. Well handled.",
                "Small calm decisions build lasting change. Today showed that.",
                "You chose presence over autopilot today. {timeSaved} well kept."
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.COMEBACK) to build(
            "cc", MessageCategory.COMEBACK,
            listOf(
                "Yesterday was full, {nickname}. A fresh page is waiting today.",
                "No shame in a heavy day. You still keep {timeSaved} saved toward {why}.",
                "What felt hardest on {app} recently? We can soften the goal if helpful.",
                "Notice, breathe, begin again. Ready for a gentle step today?",
                "Your progress is cumulative, {nickname}. Nothing resets to zero.",
                "If stress pulled you toward {app}, would a calmer pace feel better?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.WEEKLY_REPORT) to build(
            "cc", MessageCategory.WEEKLY_REPORT,
            listOf(
                "Weekly reflection: {timeSaved} saved toward {why}. Review next week's goal when ready?",
                "You kept steady on {streak} days recently, {nickname}. Want to see your next gentle step?",
                "Calm week in review: {timeSaved} returned to your own time.",
                "Would you like to hold last week's goal or ease down slightly, {nickname}?",
                "Every small taper step is optional. Ready to glance at your plan?",
                "Checking in quietly: {timeSaved} saved this month for {why}."
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.REFLECTIVE_QUESTION) to build(
            "cc", MessageCategory.REFLECTIVE_QUESTION,
            listOf(
                "What feeling arrived right before you opened {app}?",
                "How would you like to feel ten minutes from now, {nickname}?",
                "Is {app} matching your intention for {why} right now?",
                "What small thing would bring a sense of calm this hour?",
                "If you closed {app} now, what is the first gentle thing you would do?",
                "What part of your day deserves a bit more quiet attention?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.REPLACEMENT_SUGGESTION) to build(
            "cc", MessageCategory.REPLACEMENT_SUGGESTION,
            listOf(
                "Would a slow neck and shoulder stretch feel supportive?",
                "Consider sipping a glass of water before returning to {app}.",
                "A quiet 2-minute walk can settle a busy mind. Want to try?",
                "Three steady breaths in and out — ready to take a moment?",
                "Perhaps send a short kind note to a friend you appreciate.",
                "Rest your gaze on something far away for twenty seconds?"
            )
        ),
        (CompanionPersonality.CALM_COACH to MessageCategory.MEDICATION_REMINDER) to build(
            "cc", MessageCategory.MEDICATION_REMINDER,
            listOf(
                "Time for your {app}.",
                "Scheduled reminder: {app}.",
                "Reminder to take {app}.",
                "It is time for {app}, {nickname}.",
                "Your {app} reminder is scheduled for now.",
                "Reminder: mark {app} done once taken."
            )
        ),

        // ==================== PLAYFUL FRIEND ====================
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.GREETING) to build(
            "pf", MessageCategory.GREETING,
            listOf(
                "Morning, {nickname}. Ready to outsmart autopilot today?",
                "Rise and shine, {nickname}. How is the brain battery?",
                "Afternoon check-in, boss. Still winning the thumb Olympics?",
                "Hey {nickname}, day {streak} on the board. Looking sharp.",
                "Evening, {nickname}. Any good plans for {why} tonight?",
                "Night owl sighting. How is the scroll treating you, {nickname}?"
            ),
            greetingBuckets
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.SOFT_HEADS_UP) to build(
            "pf", MessageCategory.SOFT_HEADS_UP,
            listOf(
                "Plot twist, {nickname}: {minutesLeft} min left on {app} today. Still cruising?",
                "Friendly tap on the shoulder — {app} has {minutesLeft} min left on your plan.",
                "Thumb radar alert: {minutesLeft} min left on {app} before your chosen line.",
                "Quick pit stop check: saving some of that {app} time for {why}?",
                "Not to be dramatic, {nickname}, but {minutesLeft} min left on {app} today.",
                "Keeping score lightly: {minutesLeft} min left on {app} and {streak} wins in your pocket."
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.LIMIT_REACHED) to build(
            "pf", MessageCategory.LIMIT_REACHED,
            listOf(
                "Ding — you reached your {app} mark, {nickname}. 5 more min or call it a win?",
                "The {app} timer says hello. Trade this scroll for {why}, or snag 5 more?",
                "Your past self picked this {app} goal. High-five them or grab 5 min?",
                "Autopilot check: wrap up {app} or keep rolling for 5 more?",
                "That is {timeSaved} saved overall. Want to park {app} right here?",
                "Credits rolling on {app}, {nickname}. Encore of 5 min or switch scenes?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.LONG_SESSION) to build(
            "pf", MessageCategory.LONG_SESSION,
            listOf(
                "Round two on {app}? Care for a quick breather before the sequel?",
                "Whoa, {app} really pulled you in today. Ready to outsmart the scroll?",
                "Hey {nickname}, {app} bonus level unlocked — want a 60-second stretch instead?",
                "Even heroes take water breaks. Pause {app} for a minute with me?",
                "The infinite scroll is trying hard today. Want to hand it a polite pass?",
                "Plot twist idea: close {app} for one minute and see what happens?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.LATE_NIGHT) to build(
            "pf", MessageCategory.LATE_NIGHT,
            listOf(
                "Your pillow called, {nickname}. It says hi.",
                "Late-night {app} finale? Tomorrow-you might vote for sleep.",
                "Even the algorithm should go to bed sometime. Want to wind down?",
                "Still chasing one more post on {app}? How sleepy are those eyes?",
                "Quick trade offer: trade 10 min of {app} for extra sleep toward {why}?",
                "Midnight snack or midnight scroll — ready to tuck the phone in, {nickname}?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.PRAISE) to build(
            "pf", MessageCategory.PRAISE,
            listOf(
                "Under your goal again, {nickname}. That was all you.",
                "Look at you casually saving {timeSaved} for {why}. Legend move.",
                "Day {streak} unlocked. High-five from the corner of your screen.",
                "Outsmarted the scroll on {app} today, {nickname}. Clean win.",
                "Your future self is cheering right now. {timeSaved} well saved.",
                "Calm thumbs, steady wins — how good does that feel?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.COMEBACK) to build(
            "pf", MessageCategory.COMEBACK,
            listOf(
                "Plots twist happen, {nickname}. Fresh round tomorrow?",
                "No scoreboard wipe here — {timeSaved} saved still sits in your trophy case.",
                "Rough day on {app}? Even pros call a timeout and come back fresh.",
                "Want to make tomorrow's goal a tiny bit roomier while things calm down?",
                "Okay, yesterday was spicy. Ready for a relaxed comeback toward {why}?",
                "Zero shame zone. What would make today feel easier on {app}?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.WEEKLY_REPORT) to build(
            "pf", MessageCategory.WEEKLY_REPORT,
            listOf(
                "Weekly highlight reel: {timeSaved} saved for {why}. Check next week's plan, {nickname}?",
                "Sunday check-in: {timeSaved} reclaimed and {streak} days shining. Ready to peek?",
                "Not bad at all, {nickname}. Keep this week's target or trim a few minutes?",
                "You quietly stole back {timeSaved} from endless scrolling. Your call next week.",
                "Tap to see if next week's taper step looks friendly enough?",
                "Friendly recap: {timeSaved} saved toward {why}. Smooth sailing."
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.REFLECTIVE_QUESTION) to build(
            "pf", MessageCategory.REFLECTIVE_QUESTION,
            listOf(
                "Quick quiz: did you open {app} on purpose or by muscle memory?",
                "What would you do with 20 surprise minutes for {why}?",
                "If {app} froze right now, would you actually miss anything?",
                "Is boredom poking you, or is there something specific you need on {app}?",
                "What sounds funnier or nicer than scrolling {app} right now, {nickname}?",
                "Rate your current scroll vibes: genuinely fun or just habit?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.REPLACEMENT_SUGGESTION) to build(
            "pf", MessageCategory.REPLACEMENT_SUGGESTION,
            listOf(
                "Try a quick dramatic stretch like a cat waking up from a nap.",
                "Hydration quest: grab one glass of water and claim your bonus point.",
                "Take a quick 2-minute lap around the room. Beat the couch.",
                "Three big breaths, zero scrolling — up for a tiny challenge?",
                "Ping a friend with a quick hello instead of checking the feed?",
                "Step away from the screen for a minute and stare triumphantly out a window?"
            )
        ),
        (CompanionPersonality.PLAYFUL_FRIEND to MessageCategory.MEDICATION_REMINDER) to build(
            "pf", MessageCategory.MEDICATION_REMINDER,
            listOf(
                "Time for your {app}.",
                "Scheduled reminder: {app}.",
                "Reminder to take {app}.",
                "It is time for {app}, {nickname}.",
                "Your scheduled {app} reminder is due now.",
                "Reminder: mark {app} complete when taken."
            )
        )
    )
}
